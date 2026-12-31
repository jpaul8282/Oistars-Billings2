package com.example.data.service

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

data class MarketPricesSnapshot(
    val cryptoPricesUsd: Map<String, Double> = defaultCryptoPrices(),
    val eurFxRates: Map<String, Double> = defaultEurFxRates(),
    val isLiveCrypto: Boolean = false,
    val isLiveFx: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val statusNote: String = "Offline reference rates"
) {
    fun priceForSymbol(symbol: String): Double {
        val norm = symbol.trim().uppercase(Locale.US)
        return when (norm) {
            "BTC/USDT" -> cryptoPricesUsd["BTC/USDT"] ?: 94_250.0
            "ETH/USDT" -> cryptoPricesUsd["ETH/USDT"] ?: 3_420.0
            "SOL/USDT" -> cryptoPricesUsd["SOL/USDT"] ?: 198.5
            "EUR/USD" -> eurFxRates["USD"] ?: 1.0845
            else -> NeuralMarketPair.forSymbol(norm).referencePrice
        }
    }

    /**
     * Converts an amount between EUR, USD, GBP, USDC (and corridor currencies INR, BRL, NGN).
     * Uses live Frankfurter EUR rates when available, otherwise deterministic offline fallback rates.
     */
    fun convert(amount: Double, fromCurrency: String, toCurrency: String): Double {
        if (amount == 0.0 || amount.isNaN() || amount.isInfinite()) return 0.0
        val from = normalizeCurrency(fromCurrency)
        val to = normalizeCurrency(toCurrency)
        if (from == to) return amount
        val fromPerEur = eurFxRates[from] ?: 1.0
        val toPerEur = eurFxRates[to] ?: 1.0
        if (fromPerEur <= 0.0) return 0.0
        val inEur = amount / fromPerEur
        return ((inEur * toPerEur) * 10_000.0).roundToLong() / 10_000.0
    }

    fun rate(fromCurrency: String, toCurrency: String): Double =
        convert(1.0, fromCurrency, toCurrency)

    fun corridorPreview(sourceAmount: Double, sourceCurrency: String, corridor: WiseCorridor): Double =
        convert(sourceAmount, sourceCurrency, corridor.currency)

    companion object {
        private fun normalizeCurrency(code: String): String {
            val upper = code.trim().uppercase(Locale.US)
            return if (upper == "USDC") "USD" else upper
        }

        fun defaultCryptoPrices(): Map<String, Double> = mapOf(
            "BTC/USDT" to 94_250.0,
            "ETH/USDT" to 3_420.0,
            "SOL/USDT" to 198.5
        )

        fun defaultEurFxRates(): Map<String, Double> = mapOf(
            "EUR" to 1.0,
            "USD" to 1.0845,
            "USDC" to 1.0845,
            "GBP" to 0.842,
            "INR" to 91.2,
            "BRL" to 6.35,
            "NGN" to 1_680.0
        )
    }
}

object MarketDataFeedService {
    private const val COINGECKO_URL =
        "https://api.coingecko.com/api/v3/simple/price?ids=bitcoin,ethereum,solana&vs_currencies=usd"
    private const val FRANKFURTER_URL =
        "https://api.frankfurter.app/latest?from=EUR&to=USD,GBP,INR,BRL"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetchLatest(previous: MarketPricesSnapshot = MarketPricesSnapshot()): MarketPricesSnapshot =
        withContext(Dispatchers.IO) {
            val cryptoMap = previous.cryptoPricesUsd.toMutableMap()
            var isLiveCrypto = false
            runCatching {
                val req = Request.Builder().url(COINGECKO_URL).get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        json.optJSONObject("bitcoin")?.optDouble("usd")?.takeIf { it > 0.0 }?.let {
                            cryptoMap["BTC/USDT"] = it
                        }
                        json.optJSONObject("ethereum")?.optDouble("usd")?.takeIf { it > 0.0 }?.let {
                            cryptoMap["ETH/USDT"] = it
                        }
                        json.optJSONObject("solana")?.optDouble("usd")?.takeIf { it > 0.0 }?.let {
                            cryptoMap["SOL/USDT"] = it
                        }
                        isLiveCrypto = true
                    }
                }
            }

            val fxMap = previous.eurFxRates.toMutableMap().apply { putIfAbsent("EUR", 1.0) }
            var isLiveFx = false
            runCatching {
                val req = Request.Builder().url(FRANKFURTER_URL).get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val rates = JSONObject(resp.body?.string().orEmpty()).optJSONObject("rates")
                        if (rates != null) {
                            listOf("USD", "GBP", "INR", "BRL").forEach { code ->
                                rates.optDouble(code).takeIf { it > 0.0 && !it.isNaN() }?.let {
                                    fxMap[code] = it
                                    if (code == "USD") fxMap["USDC"] = it
                                }
                            }
                            isLiveFx = true
                        }
                    }
                }
            }

            val note = when {
                isLiveCrypto && isLiveFx -> "Live crypto + FX feeds"
                isLiveCrypto -> "Live crypto; offline FX fallback"
                isLiveFx -> "Live FX; offline crypto fallback"
                else -> "Offline reference rates (network unavailable)"
            }
            MarketPricesSnapshot(
                cryptoPricesUsd = cryptoMap,
                eurFxRates = fxMap,
                isLiveCrypto = isLiveCrypto,
                isLiveFx = isLiveFx,
                updatedAt = System.currentTimeMillis(),
                statusNote = note
            )
        }
}
