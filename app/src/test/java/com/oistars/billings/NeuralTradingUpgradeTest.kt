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
import com.example.data.local.WalletEntity
import com.example.data.repository.BillingRepository
import com.example.data.service.KycOnboardingService
import com.example.data.service.KycState
import com.example.data.service.KycSubmissionRequest
import com.example.data.service.LiveReadinessSnapshot
import com.example.data.service.MarketPricesSnapshot
import com.example.data.service.NeuralPnlCalculator
import com.example.data.service.TradingMode
import com.example.data.service.WiseCorridor
import com.example.util.LocalBackupManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NeuralTradingUpgradeTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var repository: BillingRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = BillingRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun pnlCalculatorComputesDailyLossUnrealizedAndCurve() {
        val now = System.currentTimeMillis()
        val prices = MarketPricesSnapshot(
            cryptoPricesUsd = mapOf("BTC/USDT" to 100_000.0, "ETH/USDT" to 3_500.0, "SOL/USDT" to 200.0)
        )
        val closedLoss = BotPositionEntity(
            id = "POS-1", mode = "PAPER", symbol = "BTC/USDT", side = "BUY",
            qty = 0.01, entryPrice = 95_000.0, notionalAmount = 950.0,
            status = "CLOSED", exitPrice = 90_000.0, realizedPnl = -50.0,
            openedAt = now - 60_000L, closedAt = now - 30_000L
        )
        val openGain = BotPositionEntity(
            id = "POS-2", mode = "PAPER", symbol = "BTC/USDT", side = "BUY",
            qty = 0.01, entryPrice = 98_000.0, notionalAmount = 980.0,
            status = "OPEN", openedAt = now - 10_000L
        )
        val summary = NeuralPnlCalculator.summarize(TradingMode.PAPER, listOf(closedLoss, openGain), prices, now)
        assertEquals(-50.0, summary.realizedPnlToday, 0.001)
        assertEquals(50.0, summary.dailyLossUsed, 0.001)
        assertEquals(20.0, summary.unrealizedPnl, 0.001)
        assertEquals(1, summary.openPositionsCount)
        assertEquals(3, summary.curvePoints.size) // Start, #1, Now
    }

    @Test
    fun atomicFxConversionAndClosePositionUpdateWalletsCorrectly() = runBlocking {
        repository.ensureDefaultTradingState()
        val prices = MarketPricesSnapshot()
        val usdOut = prices.convert(100.0, "EUR", "USD")
        assertTrue(usdOut > 100.0)
        val ngnPreview = prices.corridorPreview(100.0, "EUR", WiseCorridor.NGN)
        assertTrue(ngnPreview > 100_000.0)

        val swapped = repository.convertWalletFxAtomic("PAPER", "EUR", "USD", 100.0, usdOut)
        assertTrue(swapped)
        assertEquals(9_900.0, repository.getWallet("PAPER", "EUR")!!.availableBalance, 0.01)
        assertEquals(10_000.0 + usdOut, repository.getWallet("PAPER", "USD")!!.availableBalance, 0.01)

        val pos = BotPositionEntity(
            id = "POS-CLOSE", mode = "PAPER", symbol = "BTC/USDT", side = "BUY",
            qty = 0.01, entryPrice = 90_000.0, notionalAmount = 900.0,
            quoteCurrency = "USDC", status = "OPEN"
        )
        repository.saveBotPosition(pos)
        val closed = repository.closePaperPositionAtomic(
            position = pos,
            exitPrice = 95_000.0,
            realizedPnl = 50.0,
            settlementOrder = BotOrderEntity(
                id = "CLS-1", mode = "PAPER", symbol = "BTC/USDT", side = "SELL",
                qty = 0.01, price = 95_000.0, notionalAmount = 900.0
            )
        )
        assertTrue(closed)
        // Initial USDC 2500 + notional 900 + realized 50 = 3450
        assertEquals(3_450.0, repository.getWallet("PAPER", "USDC")!!.availableBalance, 0.01)
    }

    @Test
    fun kycOnboardingValidatesAndNeverSelfApprovesVerified() = runBlocking {
        val unready = LiveReadinessSnapshot(
            kycState = KycState.UNVERIFIED,
            backendBaseUrl = "http://10.0.2.2:5001",
            authSessionReady = false,
            livePayoutModeEnabled = false
        )
        val invalid = KycOnboardingService.submit(
            KycSubmissionRequest("A", "ZZZ", "Passport", "12"),
            unready
        )
        assertFalse(invalid.accepted)

        val valid = KycOnboardingService.submit(
            KycSubmissionRequest("Jurgen Paul Westerveld", "NL", "Passport", "DOC-123456"),
            unready
        )
        assertTrue(valid.accepted)
        assertEquals(KycState.PENDING, valid.newState)
        assertFalse(valid.syncedToBackend)
    }

    @Test
    fun encryptedBackupRoundTripsTradingWalletsConfigOrdersAndPositions() = runBlocking {
        val profileStore = BusinessProfileStore(context)
        database.walletDao().upsertWallet(WalletEntity("PAPER_EUR", "PAPER", "EUR", 7_777.0, 123.0))
        database.botConfigDao().upsertConfig(
            BotConfigEntity(symbol = "ETH/USDT", maxOrderAmount = 222.0, kycStatus = "PENDING", signalAlertsEnabled = true)
        )
        database.botOrderDao().insertOrder(
            BotOrderEntity(id = "ORD-BK-1", symbol = "ETH/USDT", side = "BUY", qty = 0.1, price = 3_400.0, notionalAmount = 340.0)
        )
        database.botPositionDao().insertPosition(
            BotPositionEntity(id = "POS-BK-1", symbol = "ETH/USDT", side = "BUY", qty = 0.1, entryPrice = 3_400.0, notionalAmount = 340.0)
        )

        val tempFile = File.createTempFile("oistars_neural_backup", ".json", context.cacheDir)
        val uri = Uri.fromFile(tempFile)
        val exportResult = LocalBackupManager.exportEncryptedBackup(context, database, profileStore, uri, "StrongPass123!")
        assertTrue(exportResult.isSuccess)
        assertEquals(1, exportResult.getOrThrow().tradingWalletsCount)
        assertEquals(1, exportResult.getOrThrow().botOrdersCount)
        assertEquals(1, exportResult.getOrThrow().botPositionsCount)

        // Restore into a fresh database
        val freshDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val restoreResult = LocalBackupManager.restoreEncryptedBackup(context, freshDb, profileStore, uri, "StrongPass123!")
            assertTrue(restoreResult.isSuccess)
            assertEquals(7_777.0, freshDb.walletDao().getWalletById("PAPER_EUR")!!.availableBalance, 0.01)
            assertEquals("ETH/USDT", freshDb.botConfigDao().getConfigOnce()!!.symbol)
            assertTrue(freshDb.botConfigDao().getConfigOnce()!!.signalAlertsEnabled)
            assertEquals(1, freshDb.botOrderDao().getAllOrdersOnce().size)
            assertEquals(1, freshDb.botPositionDao().getAllPositionsOnce().size)
        } finally {
            freshDb.close()
            tempFile.delete()
        }
    }
}
