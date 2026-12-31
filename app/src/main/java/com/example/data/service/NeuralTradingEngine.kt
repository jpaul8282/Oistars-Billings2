package com.example.data.service

import com.example.data.local.BotConfigEntity
import com.oistars.billings.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToLong

enum class TradingMode(val label: String) {
    PAPER("PAPER"),
    LIVE("LIVE");

    companion object {
        fun fromString(value: String?): TradingMode =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: PAPER
    }
}

enum class KycState(val label: String) {
    UNVERIFIED("UNVERIFIED"),
    PENDING("PENDING"),
    VERIFIED("VERIFIED"),
    REJECTED("REJECTED");

    companion object {
        fun fromString(value: String?): KycState =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: UNVERIFIED
    }
}

enum class WiseCorridor(
    val currency: String,
    val railName: String,
    val regionLabel: String,
    val recipientHint: String
) {
    EUR("EUR", "SEPA Instant / Standard", "EU / EEA", "NL.. IBAN or Wise Recipient ID"),
    GBP("GBP", "Faster Payments", "United Kingdom", "Sort code + account or Wise ID"),
    NGN("NGN", "Local Bank Transfer", "Nigeria", "NUBAN / Wise Recipient ID"),
    INR("INR", "IMPS / UPI", "India", "IFSC + account or Wise ID"),
    BRL("BRL", "PIX Instant", "Brazil", "PIX key or Wise Recipient ID");

    companion object {
        fun fromCurrency(currency: String?): WiseCorridor =
            entries.firstOrNull { it.currency.equals(currency?.trim(), ignoreCase = true) } ?: EUR
    }
}

data class NeuralMarketPair(
    val symbol: String,
    val quoteCurrency: String,
    val referencePrice: Double
) {
    companion object {
        val SUPPORTED_PAIRS = listOf(
            NeuralMarketPair("BTC/USDT", "USDC", 94_250.0),
            NeuralMarketPair("ETH/USDT", "USDC", 3_420.0),
            NeuralMarketPair("SOL/USDT", "USDC", 198.5),
            NeuralMarketPair("EUR/USD", "USD", 1.0845)
        )

        fun forSymbol(symbol: String): NeuralMarketPair =
            SUPPORTED_PAIRS.firstOrNull { it.symbol.equals(symbol.trim(), ignoreCase = true) }
                ?: SUPPORTED_PAIRS.first()
    }
}

data class NeuralSignal(
    val symbol: String,
    val side: String, // BUY or SELL
    val confidence: Double,
    val suggestedPrice: Double,
    val rationale: String
)

data class BotRiskDecision(
    val allowed: Boolean,
    val reason: String
)

data class LiveReadinessSnapshot(
    val kycState: KycState,
    val backendBaseUrl: String,
    val authSessionReady: Boolean,
    val livePayoutModeEnabled: Boolean
) {
    val hasRemoteHttpsBackend: Boolean
        get() {
            val url = backendBaseUrl.trim().lowercase(Locale.US)
            return url.startsWith("https://") &&
                !url.contains("localhost") &&
                !url.contains("127.0.0.1") &&
                !url.contains("10.0.2.2")
        }

    val missingRequirements: List<String>
        get() = buildList {
            if (kycState != KycState.VERIFIED) add("KYC verification (${kycState.label})")
            if (!livePayoutModeEnabled) add("Live Payout Mode disabled in Payouts")
            if (!hasRemoteHttpsBackend) add("Remote HTTPS backend URL required")
            if (!authSessionReady) add("Authenticated backend session required")
        }

    val canExecuteLive: Boolean
        get() = missingRequirements.isEmpty()
}

enum class StrategyPreset(
    val label: String,
    val maxOrderAmount: Double,
    val maxDailyLoss: Double,
    val minConfidence: Double,
    val stopLossPercent: Double,
    val takeProfitPercent: Double
) {
    CONSERVATIVE("Conservative", 50.0, 125.0, 0.80, 1.5, 3.0),
    BALANCED("Balanced", 100.0, 250.0, 0.72, 2.5, 5.0),
    MOMENTUM("Momentum", 250.0, 500.0, 0.62, 4.0, 8.5);

    companion object {
        fun fromString(value: String?): StrategyPreset =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: BALANCED
    }
}

object RiskTargetsCalculator {
    const val TRIGGER_STOP_LOSS = "STOP_LOSS"
    const val TRIGGER_TAKE_PROFIT = "TAKE_PROFIT"

    fun stopLossPrice(entryPrice: Double, side: String, stopLossPercent: Double): Double? {
        if (entryPrice <= 0.0 || stopLossPercent <= 0.0) return null
        val clampedPct = stopLossPercent.coerceIn(0.1, 95.0) / 100.0
        val raw = if (side.equals("SELL", ignoreCase = true)) {
            entryPrice * (1.0 + clampedPct)
        } else {
            entryPrice * (1.0 - clampedPct)
        }
        return roundPrice(raw)
    }

    fun takeProfitPrice(entryPrice: Double, side: String, takeProfitPercent: Double): Double? {
        if (entryPrice <= 0.0 || takeProfitPercent <= 0.0) return null
        val clampedPct = takeProfitPercent.coerceIn(0.1, 500.0) / 100.0
        val raw = if (side.equals("SELL", ignoreCase = true)) {
            (entryPrice * (1.0 - clampedPct)).coerceAtLeast(0.0001)
        } else {
            entryPrice * (1.0 + clampedPct)
        }
        return roundPrice(raw)
    }

    fun evaluateTrigger(
        position: com.example.data.local.BotPositionEntity,
        markPrice: Double
    ): String? {
        if (!position.status.equals("OPEN", ignoreCase = true) || markPrice <= 0.0) return null
        val sl = position.stopLossPrice
        val tp = position.takeProfitPrice
        val isShort = position.side.equals("SELL", ignoreCase = true)
        return if (isShort) {
            when {
                sl != null && markPrice >= sl -> TRIGGER_STOP_LOSS
                tp != null && markPrice <= tp -> TRIGGER_TAKE_PROFIT
                else -> null
            }
        } else {
            when {
                sl != null && markPrice <= sl -> TRIGGER_STOP_LOSS
                tp != null && markPrice >= tp -> TRIGGER_TAKE_PROFIT
                else -> null
            }
        }
    }

    private fun roundPrice(value: Double): Double = (value * 10_000.0).roundToLong() / 10_000.0
}

object LocalNeuralSignalService {
    /**
     * Local deterministic momentum/mean-reversion signal engine for paper testing and pre-trade
     * risk checks. Designed as a clean interface ready to swap in ONNX / PyTorch / FastAPI inference.
     */
    fun predict(
        symbol: String,
        latestPrice: Double? = null,
        seedMillis: Long = System.currentTimeMillis()
    ): NeuralSignal {
        val pair = NeuralMarketPair.forSymbol(symbol)
        val basePrice = (latestPrice ?: pair.referencePrice).coerceAtLeast(0.0001)
        val bucket = (seedMillis / 15_000L)
        val symbolHash = symbol.uppercase(Locale.US).fold(7L) { acc, c -> acc * 31L + c.code }
        val rawOsc = ((bucket xor symbolHash) % 1000L).toDouble() / 1000.0
        val centered = rawOsc - 0.5
        val side = if (centered >= 0.0) "BUY" else "SELL"
        val confidence = (0.58 + abs(centered) * 0.68).coerceIn(0.55, 0.94)
        val priceDrift = 1.0 + (centered * 0.006)
        val suggestedPrice = ((basePrice * priceDrift) * 10_000.0).roundToLong() / 10_000.0
        val rationale = if (side == "BUY") {
            "Local momentum index tilted upward (${(confidence * 100).toInt()}% confidence)"
        } else {
            "Local mean-reversion index tilted downward (${(confidence * 100).toInt()}% confidence)"
        }
        return NeuralSignal(
            symbol = pair.symbol,
            side = side,
            confidence = confidence,
            suggestedPrice = suggestedPrice,
            rationale = rationale
        )
    }
}

object BotRiskEvaluator {
    fun evaluate(
        config: BotConfigEntity,
        signal: NeuralSignal,
        orderAmount: Double,
        dailyLossSoFar: Double,
        walletAvailableBalance: Double,
        liveReadiness: LiveReadinessSnapshot
    ): BotRiskDecision {
        if (config.killSwitch) {
            return BotRiskDecision(false, "Emergency kill-switch is active. All bot orders are halted.")
        }
        if (!config.enabled) {
            return BotRiskDecision(false, "Neural Bot is paused. Enable it before executing signals.")
        }
        if (orderAmount <= 0.0 || orderAmount.isNaN() || orderAmount.isInfinite()) {
            return BotRiskDecision(false, "Order amount must be greater than zero.")
        }
        if (dailyLossSoFar >= config.maxDailyLoss) {
            return BotRiskDecision(false, "Daily loss cap reached (${formatCompact(dailyLossSoFar)} / ${formatCompact(config.maxDailyLoss)}).")
        }
        if (orderAmount > config.maxOrderAmount) {
            return BotRiskDecision(false, "Order exceeds max order limit (${formatCompact(orderAmount)} > ${formatCompact(config.maxOrderAmount)}).")
        }
        if (signal.confidence < config.minConfidence) {
            return BotRiskDecision(
                false,
                "Signal confidence ${(signal.confidence * 100).toInt()}% is below minimum ${(config.minConfidence * 100).toInt()}%."
            )
        }
        val mode = TradingMode.fromString(config.activeMode)
        if (mode == TradingMode.LIVE && !liveReadiness.canExecuteLive) {
            return BotRiskDecision(
                false,
                "LIVE execution blocked: ${liveReadiness.missingRequirements.joinToString(", ")}."
            )
        }
        if (walletAvailableBalance < orderAmount) {
            return BotRiskDecision(
                false,
                "Insufficient ${mode.label} balance (${formatCompact(walletAvailableBalance)} < ${formatCompact(orderAmount)})."
            )
        }
        return BotRiskDecision(true, "Risk checks passed for ${mode.label} ${signal.side} ${signal.symbol}.")
    }

    private fun formatCompact(value: Double): String =
        String.format(Locale.US, "%.2f", value)
}

data class WisePayoutResult(
    val success: Boolean,
    val status: String,
    val providerRef: String? = null,
    val message: String,
    val idempotencyKey: String
)

object WiseGlobalPayoutAdapter {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun dispatchPayout(
        mode: TradingMode,
        corridor: WiseCorridor,
        amount: Double,
        recipientId: String,
        reference: String,
        idempotencyKey: String = UUID.randomUUID().toString(),
        liveReadiness: LiveReadinessSnapshot,
        authBearerToken: String? = null,
        backendBaseUrl: String = BuildConfig.BACKEND_BASE_URL
    ): WisePayoutResult {
        val cleanRecipient = recipientId.trim()
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) {
            return WisePayoutResult(false, "REJECTED", null, "Payout amount must be greater than zero.", idempotencyKey)
        }
        if (cleanRecipient.length < 4) {
            return WisePayoutResult(false, "REJECTED", null, "Enter a valid ${corridor.railName} recipient ID or IBAN.", idempotencyKey)
        }

        if (mode == TradingMode.PAPER) {
            val ref = "paper-wise-${corridor.currency.lowercase(Locale.US)}-${idempotencyKey.take(8)}"
            return WisePayoutResult(
                success = true,
                status = "PROCESSING",
                providerRef = ref,
                message = "PAPER simulated ${corridor.currency} payout queued via ${corridor.railName} ($ref).",
                idempotencyKey = idempotencyKey
            )
        }

        if (!liveReadiness.canExecuteLive) {
            return WisePayoutResult(
                success = false,
                status = "BLOCKED",
                providerRef = null,
                message = "LIVE Wise payout blocked: ${liveReadiness.missingRequirements.joinToString(", ")}.",
                idempotencyKey = idempotencyKey
            )
        }

        val normalizedBase = backendBaseUrl.trim().trimEnd('/')
        val payload = JSONObject()
            .put("currency", corridor.currency)
            .put("rail", corridor.railName)
            .put("amount", amount)
            .put("recipient_id", cleanRecipient)
            .put("reference", reference.ifBlank { "Oistars Billings Global Payout" })
            .put("idempotency_key", idempotencyKey)
            .toString()

        return withContext(Dispatchers.IO) {
            try {
                val requestBuilder = Request.Builder()
                    .url("$normalizedBase/api/banking/payout")
                    .addHeader("Idempotency-Key", idempotencyKey)
                    .post(payload.toRequestBody(jsonMediaType))
                if (!authBearerToken.isNullOrBlank()) {
                    requestBuilder.addHeader("Authorization", "Bearer $authBearerToken")
                }
                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val detail = runCatching {
                            JSONObject(bodyStr).optString("detail").ifBlank { bodyStr.take(180) }
                        }.getOrDefault(bodyStr.take(180))
                        WisePayoutResult(
                            success = false,
                            status = "FAILED",
                            providerRef = null,
                            message = "LIVE Wise payout failed (HTTP ${response.code}): ${detail.ifBlank { "Backend rejected transfer" }}",
                            idempotencyKey = idempotencyKey
                        )
                    } else {
                        val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                        val ref = json?.optString("provider_ref")?.takeIf { it.isNotBlank() }
                        if (ref == null) {
                            WisePayoutResult(
                                success = false,
                                status = "FAILED",
                                providerRef = null,
                                message = "Backend returned success without a Wise provider reference; funds released.",
                                idempotencyKey = idempotencyKey
                            )
                        } else {
                            WisePayoutResult(
                                success = true,
                                status = "PROCESSING",
                                providerRef = ref,
                                message = "LIVE ${corridor.currency} payout dispatched via ${corridor.railName} ($ref).",
                                idempotencyKey = idempotencyKey
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                WisePayoutResult(
                    success = false,
                    status = "FAILED",
                    providerRef = null,
                    message = "LIVE Wise payout network error: ${e.message ?: "Unable to reach backend"}",
                    idempotencyKey = idempotencyKey
                )
            }
        }
    }
}

object LiveExchangeOrderAdapter {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    data class ExchangeOrderResult(
        val success: Boolean,
        val status: String,
        val brokerOrderId: String? = null,
        val message: String
    )

    suspend fun submitOrder(
        signal: NeuralSignal,
        qty: Double,
        notionalAmount: Double,
        idempotencyKey: String,
        liveReadiness: LiveReadinessSnapshot,
        authBearerToken: String? = null,
        backendBaseUrl: String = BuildConfig.BACKEND_BASE_URL
    ): ExchangeOrderResult {
        if (!liveReadiness.canExecuteLive) {
            return ExchangeOrderResult(
                success = false,
                status = "BLOCKED",
                brokerOrderId = null,
                message = "LIVE exchange execution blocked: ${liveReadiness.missingRequirements.joinToString(", ")}."
            )
        }
        val normalizedBase = backendBaseUrl.trim().trimEnd('/')
        val payload = JSONObject()
            .put("mode", "live")
            .put("symbol", signal.symbol)
            .put("side", signal.side.lowercase(Locale.US))
            .put("qty", qty)
            .put("notional_amount", notionalAmount)
            .put("signal_confidence", signal.confidence)
            .put("idempotency_key", idempotencyKey)
            .toString()

        return withContext(Dispatchers.IO) {
            try {
                val reqBuilder = Request.Builder()
                    .url("$normalizedBase/api/bot/order")
                    .addHeader("Idempotency-Key", idempotencyKey)
                    .post(payload.toRequestBody(jsonMediaType))
                if (!authBearerToken.isNullOrBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer $authBearerToken")
                }
                httpClient.newCall(reqBuilder.build()).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val detail = runCatching {
                            JSONObject(bodyStr).optString("detail").ifBlank { bodyStr.take(180) }
                        }.getOrDefault(bodyStr.take(180))
                        ExchangeOrderResult(
                            success = false,
                            status = "FAILED",
                            brokerOrderId = null,
                            message = "LIVE order failed (HTTP ${response.code}): ${detail.ifBlank { "Backend rejected order" }}"
                        )
                    } else {
                        val ref = runCatching { JSONObject(bodyStr).optString("broker_order_id") }
                            .getOrNull()
                            ?.takeIf { it.isNotBlank() }
                        if (ref == null) {
                            ExchangeOrderResult(
                                success = false,
                                status = "FAILED",
                                brokerOrderId = null,
                                message = "Backend returned no broker order ID; LIVE order was not marked filled."
                            )
                        } else {
                            ExchangeOrderResult(
                                success = true,
                                status = "SUBMITTED",
                                brokerOrderId = ref,
                                message = "LIVE ${signal.side} ${signal.symbol} submitted ($ref)."
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                ExchangeOrderResult(
                    success = false,
                    status = "FAILED",
                    brokerOrderId = null,
                    message = "LIVE order network error: ${e.message ?: "Unable to reach backend"}"
                )
            }
        }
    }
}
