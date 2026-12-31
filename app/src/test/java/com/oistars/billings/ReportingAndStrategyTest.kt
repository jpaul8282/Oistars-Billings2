package com.oistars.billings

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.BotConfigEntity
import com.example.data.local.BotOrderEntity
import com.example.data.local.BotPositionEntity
import com.example.data.local.BusinessProfileStore
import com.example.data.local.ExpenseEntity
import com.example.data.model.BusinessProfile
import com.example.data.service.RiskTargetsCalculator
import com.example.data.service.StrategyPreset
import com.example.data.service.TradingMode
import com.example.util.ExpensesCsvExporter
import com.example.util.LocalBackupManager
import com.example.util.NeuralBotCsvExporter
import com.example.util.VatReportPdfExporter
import com.example.util.VatSummaryCalculator
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportingAndStrategyTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun strategyPresetLookupAndOrdering() {
        assertEquals(StrategyPreset.CONSERVATIVE, StrategyPreset.fromString("conservative"))
        assertEquals(StrategyPreset.MOMENTUM, StrategyPreset.fromString("MOMENTUM"))
        assertEquals(StrategyPreset.BALANCED, StrategyPreset.fromString("unknown_value"))
        assertEquals(StrategyPreset.BALANCED, StrategyPreset.fromString(null))
        assertTrue(StrategyPreset.CONSERVATIVE.stopLossPercent < StrategyPreset.MOMENTUM.stopLossPercent)
        assertTrue(StrategyPreset.CONSERVATIVE.takeProfitPercent < StrategyPreset.MOMENTUM.takeProfitPercent)
        assertTrue(StrategyPreset.CONSERVATIVE.minConfidence > StrategyPreset.MOMENTUM.minConfidence)
    }

    @Test
    fun riskTargetsCalculatorHandlesLongShortAndClosedPositions() {
        val longSl = RiskTargetsCalculator.stopLossPrice(100.0, "BUY", 2.5)
        val longTp = RiskTargetsCalculator.takeProfitPrice(100.0, "BUY", 5.0)
        assertEquals(97.5, longSl!!, 0.001)
        assertEquals(105.0, longTp!!, 0.001)

        val shortSl = RiskTargetsCalculator.stopLossPrice(100.0, "SELL", 2.5)
        val shortTp = RiskTargetsCalculator.takeProfitPrice(100.0, "SELL", 5.0)
        assertEquals(102.5, shortSl!!, 0.001)
        assertEquals(95.0, shortTp!!, 0.001)

        assertNull(RiskTargetsCalculator.stopLossPrice(0.0, "BUY", 2.5))
        assertNull(RiskTargetsCalculator.takeProfitPrice(100.0, "BUY", 0.0))

        val longPos = BotPositionEntity(
            id = "POS-L",
            mode = "PAPER",
            symbol = "BTC/USDT",
            side = "BUY",
            qty = 0.01,
            entryPrice = 100.0,
            notionalAmount = 1.0,
            status = "OPEN",
            stopLossPrice = longSl,
            takeProfitPrice = longTp
        )
        assertEquals(RiskTargetsCalculator.TRIGGER_STOP_LOSS, RiskTargetsCalculator.evaluateTrigger(longPos, 97.5))
        assertEquals(RiskTargetsCalculator.TRIGGER_TAKE_PROFIT, RiskTargetsCalculator.evaluateTrigger(longPos, 105.5))
        assertNull(RiskTargetsCalculator.evaluateTrigger(longPos, 101.0))

        val closedLong = longPos.copy(status = "CLOSED")
        assertNull(RiskTargetsCalculator.evaluateTrigger(closedLong, 90.0))

        val shortPos = longPos.copy(
            id = "POS-S",
            side = "SELL",
            stopLossPrice = shortSl,
            takeProfitPrice = shortTp
        )
        assertEquals(RiskTargetsCalculator.TRIGGER_STOP_LOSS, RiskTargetsCalculator.evaluateTrigger(shortPos, 103.0))
        assertEquals(RiskTargetsCalculator.TRIGGER_TAKE_PROFIT, RiskTargetsCalculator.evaluateTrigger(shortPos, 94.0))
        assertNull(RiskTargetsCalculator.evaluateTrigger(shortPos, 100.0))
    }

    @Test
    fun expensesCsvContainsBomHeaderAndNeutralizesFormulas() {
        val expenses = listOf(
            ExpenseEntity(
                id = "EXP-100",
                vendorName = "=SUM(A1:A2)",
                category = "SOFTWARE",
                description = "+cmd|' /C calc'!A0",
                netAmount = 100.0,
                vatRate = 21.0,
                vatAmount = 21.0,
                grossAmount = 121.0,
                currency = "EUR",
                receiptRef = "INV-77",
                notes = "@evil"
            )
        )
        val csv = ExpensesCsvExporter.buildCsvContent(expenses, BusinessProfile(legalName = "Oistars B.V."))
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("Expense ID"))
        assertTrue(csv.contains("VAT Amount (Deductible)"))
        assertTrue(csv.contains("'=SUM(A1:A2)"))
        assertTrue(csv.contains("'+cmd|' /C calc'!A0"))
        assertTrue(csv.contains("'@evil"))
        assertTrue(csv.contains("121.00"))
    }

    @Test
    fun neuralBotCsvIsModeScopedAndIncludesOrdersAndPositions() {
        val paperOrder = BotOrderEntity(
            id = "ORD-P1", mode = "PAPER", symbol = "BTC/USDT", side = "BUY",
            qty = 0.01, price = 95_000.0, notionalAmount = 950.0, signalConfidence = 0.82,
            status = "FILLED", brokerOrderId = "PAPER-1"
        )
        val liveOrder = BotOrderEntity(
            id = "ORD-L1", mode = "LIVE", symbol = "ETH/USDT", side = "SELL",
            qty = 0.1, price = 3_400.0, notionalAmount = 340.0, signalConfidence = 0.77,
            status = "SUBMITTED", brokerOrderId = "LIVE-1"
        )
        val paperPos = BotPositionEntity(
            id = "POS-P1", mode = "PAPER", symbol = "BTC/USDT", side = "BUY",
            qty = 0.01, entryPrice = 95_000.0, exitPrice = 99_750.0,
            notionalAmount = 950.0, realizedPnl = 47.50, status = "TP_CLOSED"
        )
        val livePos = BotPositionEntity(
            id = "POS-L1", mode = "LIVE", symbol = "ETH/USDT", side = "SELL",
            qty = 0.1, entryPrice = 3_400.0, notionalAmount = 340.0, status = "OPEN"
        )

        val csv = NeuralBotCsvExporter.buildCsvContent(
            mode = TradingMode.PAPER,
            orders = listOf(paperOrder, liveOrder),
            positions = listOf(paperPos, livePos)
        )
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("ORDER"))
        assertTrue(csv.contains("ORD-P1"))
        assertTrue(csv.contains("POSITION"))
        assertTrue(csv.contains("POS-P1"))
        assertTrue(csv.contains("47.50"))
        assertTrue(csv.contains("TP_CLOSED"))
        assertFalse(csv.contains("ORD-L1"))
        assertFalse(csv.contains("POS-L1"))
    }

    @Test
    fun vatReportPdfGeneratesNonEmptyPdfFile() {
        val summary = VatSummaryCalculator.computeQuarterSummary(
            invoices = emptyList(),
            expenses = listOf(
                ExpenseEntity(
                    id = "EXP-VAT-1",
                    vendorName = "Cloud Host",
                    category = "HOSTING",
                    netAmount = 200.0,
                    vatRate = 21.0,
                    vatAmount = 42.0,
                    grossAmount = 242.0
                )
            ),
            year = 2026,
            quarter = 4
        )
        val file = VatReportPdfExporter.generateVatReportPdf(
            context = context,
            summary = summary,
            businessProfile = BusinessProfile(legalName = "Oistars B.V.")
        )
        try {
            assertTrue(file.exists())
            assertTrue(file.length() > 100L)
            assertTrue(file.readText(Charsets.UTF_8).startsWith("%PDF-1.4"))
        } finally {
            file.delete()
        }
    }

    @Test
    fun localBackupV9RoundTripsStrategyPresetAndSlTpFields() = runBlocking {
        val profileStore = BusinessProfileStore(context)
        database.botConfigDao().upsertConfig(
            BotConfigEntity(
                symbol = "SOL/USDT",
                strategyPreset = StrategyPreset.MOMENTUM.name,
                stopLossPercent = 4.0,
                takeProfitPercent = 8.5
            )
        )
        database.botPositionDao().insertPosition(
            BotPositionEntity(
                id = "POS-SLTP-1",
                mode = "PAPER",
                symbol = "SOL/USDT",
                side = "BUY",
                qty = 1.0,
                entryPrice = 200.0,
                notionalAmount = 200.0,
                status = "OPEN",
                stopLossPrice = 192.0,
                takeProfitPrice = 217.0
            )
        )

        val tempFile = File.createTempFile("oistars_v9_backup", ".json", context.cacheDir)
        val uri = Uri.fromFile(tempFile)
        val freshDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val exportRes = LocalBackupManager.exportEncryptedBackup(context, database, profileStore, uri, "BackupPass99!")
            assertTrue(exportRes.isSuccess)
            val restoreRes = LocalBackupManager.restoreEncryptedBackup(context, freshDb, profileStore, uri, "BackupPass99!")
            assertTrue(restoreRes.isSuccess)

            val restoredCfg = freshDb.botConfigDao().getConfigOnce()
            assertNotNull(restoredCfg)
            assertEquals("MOMENTUM", restoredCfg!!.strategyPreset)
            assertEquals(4.0, restoredCfg.stopLossPercent, 0.001)
            assertEquals(8.5, restoredCfg.takeProfitPercent, 0.001)

            val restoredPos = freshDb.botPositionDao().getAllPositionsOnce().first()
            assertEquals(192.0, restoredPos.stopLossPrice!!, 0.001)
            assertEquals(217.0, restoredPos.takeProfitPrice!!, 0.001)
        } finally {
            freshDb.close()
            tempFile.delete()
        }
    }
}
