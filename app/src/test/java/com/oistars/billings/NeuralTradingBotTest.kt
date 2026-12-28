package com.oistars.billings

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.BotConfigEntity
import com.example.data.local.WalletEntity
import com.example.data.service.BotRiskEvaluator
import com.example.data.service.KycState
import com.example.data.service.LiveReadinessSnapshot
import com.example.data.service.NeuralSignal
import com.example.data.service.TradingMode
import com.example.data.service.WiseCorridor
import com.example.data.service.WiseGlobalPayoutAdapter
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NeuralTradingBotTest {

    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun readyLive() = LiveReadinessSnapshot(
        kycState = KycState.VERIFIED,
        backendBaseUrl = "https://api.oistars-billings.example",
        authSessionReady = true,
        livePayoutModeEnabled = true
    )

    private fun unreadyLive() = LiveReadinessSnapshot(
        kycState = KycState.UNVERIFIED,
        backendBaseUrl = "http://10.0.2.2:5001",
        authSessionReady = false,
        livePayoutModeEnabled = false
    )

    private val strongSignal = NeuralSignal(
        symbol = "BTC/USDT",
        side = "BUY",
        confidence = 0.85,
        suggestedPrice = 94_000.0,
        rationale = "Test signal"
    )

    @Test
    fun killSwitchAndDisabledBotBlockExecution() {
        val killed = BotConfigEntity(enabled = true, killSwitch = true)
        val decisionKilled = BotRiskEvaluator.evaluate(killed, strongSignal, 50.0, 0.0, 1000.0, unreadyLive())
        assertFalse(decisionKilled.allowed)
        assertTrue(decisionKilled.reason.contains("kill-switch", ignoreCase = true))

        val disabled = BotConfigEntity(enabled = false, killSwitch = false)
        val decisionDisabled = BotRiskEvaluator.evaluate(disabled, strongSignal, 50.0, 0.0, 1000.0, unreadyLive())
        assertFalse(decisionDisabled.allowed)
    }

    @Test
    fun riskLimitsEnforceOrderCapDailyLossAndConfidence() {
        val cfg = BotConfigEntity(
            enabled = true,
            killSwitch = false,
            maxOrderAmount = 100.0,
            maxDailyLoss = 250.0,
            minConfidence = 0.72,
            activeMode = "PAPER"
        )

        val overOrder = BotRiskEvaluator.evaluate(cfg, strongSignal, 150.0, 0.0, 1000.0, unreadyLive())
        assertFalse(overOrder.allowed)
        assertTrue(overOrder.reason.contains("max order", ignoreCase = true))

        val overDailyLoss = BotRiskEvaluator.evaluate(cfg, strongSignal, 50.0, 250.0, 1000.0, unreadyLive())
        assertFalse(overDailyLoss.allowed)
        assertTrue(overDailyLoss.reason.contains("Daily loss", ignoreCase = true))

        val lowConfidence = strongSignal.copy(confidence = 0.60)
        val belowConf = BotRiskEvaluator.evaluate(cfg, lowConfidence, 50.0, 0.0, 1000.0, unreadyLive())
        assertFalse(belowConf.allowed)
        assertTrue(belowConf.reason.contains("confidence", ignoreCase = true))

        val valid = BotRiskEvaluator.evaluate(cfg, strongSignal, 75.0, 50.0, 1000.0, unreadyLive())
        assertTrue(valid.allowed)
    }

    @Test
    fun liveModeBlockedWithoutKycBackendAuthAndLivePayoutMode() {
        val liveCfg = BotConfigEntity(
            enabled = true,
            killSwitch = false,
            activeMode = "LIVE",
            maxOrderAmount = 100.0,
            minConfidence = 0.72
        )
        val blocked = BotRiskEvaluator.evaluate(liveCfg, strongSignal, 50.0, 0.0, 500.0, unreadyLive())
        assertFalse(blocked.allowed)
        assertTrue(blocked.reason.contains("LIVE execution blocked"))
        assertTrue(blocked.reason.contains("KYC"))

        val allowed = BotRiskEvaluator.evaluate(liveCfg, strongSignal, 50.0, 0.0, 500.0, readyLive())
        assertTrue(allowed.allowed)
    }

    @Test
    fun paperAndLiveWalletsAreIsolatedAndAtomicDebitNeverOverdraws() = runBlocking {
        val dao = database.walletDao()
        dao.insertWalletsIfAbsent(
            listOf(
                WalletEntity(WalletEntity.key("PAPER", "EUR"), "PAPER", "EUR", 500.0, 0.0),
                WalletEntity(WalletEntity.key("LIVE", "EUR"), "LIVE", "EUR", 0.0, 0.0)
            )
        )

        val liveDebitRows = dao.debitAvailableAtomic(WalletEntity.key("LIVE", "EUR"), 10.0, System.currentTimeMillis())
        assertEquals(0, liveDebitRows)

        val paperOverdrawRows = dao.debitAvailableAtomic(WalletEntity.key("PAPER", "EUR"), 600.0, System.currentTimeMillis())
        assertEquals(0, paperOverdrawRows)

        val paperDebitRows = dao.lockFundsAtomic(WalletEntity.key("PAPER", "EUR"), 150.0, System.currentTimeMillis())
        assertEquals(1, paperDebitRows)

        val paperWallet = dao.getWalletById(WalletEntity.key("PAPER", "EUR"))
        val liveWallet = dao.getWalletById(WalletEntity.key("LIVE", "EUR"))
        assertNotNull(paperWallet)
        assertNotNull(liveWallet)
        assertEquals(350.0, paperWallet!!.availableBalance, 0.001)
        assertEquals(150.0, paperWallet.lockedBalance, 0.001)
        assertEquals(0.0, liveWallet!!.availableBalance, 0.001)
    }

    @Test
    fun wisePayoutSimulatesInPaperAndBlocksInUnreadyLive() = runBlocking {
        val paper = WiseGlobalPayoutAdapter.dispatchPayout(
            mode = TradingMode.PAPER,
            corridor = WiseCorridor.GBP,
            amount = 100.0,
            recipientId = "wise-uk-12345",
            reference = "Test",
            liveReadiness = unreadyLive()
        )
        assertTrue(paper.success)
        assertTrue(paper.providerRef?.startsWith("paper-wise-gbp-") == true)

        val liveBlocked = WiseGlobalPayoutAdapter.dispatchPayout(
            mode = TradingMode.LIVE,
            corridor = WiseCorridor.EUR,
            amount = 100.0,
            recipientId = "NL43INGB0006372146",
            reference = "Test",
            liveReadiness = unreadyLive()
        )
        assertFalse(liveBlocked.success)
        assertEquals("BLOCKED", liveBlocked.status)
    }
}
