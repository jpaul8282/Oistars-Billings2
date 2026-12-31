package com.example.data.security

/**
 * Deterministic risk and step-up verification rules for payouts and high-value transfers.
 *
 * Rules:
 * - Step-up verification required strictly above €500.00 (> 50_000 minor units).
 * - Large-amount alert flagged strictly above €5,000.00 (> 500_000 minor units).
 * - Velocity alert flagged when the 6th+ transfer/payout occurs inside the rolling window.
 */
object TransactionRiskGuard {
    const val STEP_UP_THRESHOLD_MINOR = 50_000L       // €500.00
    const val LARGE_AMOUNT_THRESHOLD_MINOR = 500_000L // €5,000.00
    const val VELOCITY_FLAG_COUNT = 6                 // 6th transfer in window triggers flag
    const val VELOCITY_WINDOW_MS = 10 * 60 * 1000L    // 10-minute rolling window

    enum class RiskRule(val ruleKey: String, val riskScore: Int) {
        LARGE_AMOUNT("large_amount", 72),
        VELOCITY("velocity", 68)
    }

    data class TransactionRiskFlag(
        val rule: RiskRule,
        val summary: String,
        val details: String,
        val riskScore: Int = rule.riskScore
    )

    fun toMinorUnits(amount: Double): Long = kotlin.math.round(amount * 100.0).toLong()

    /**
     * Returns true when the transfer/payout strictly exceeds €500.00 (50_000 cents)
     * and therefore requires Aegis / biometric step-up verification.
     */
    fun requiresStepUp(amountMinor: Long): Boolean = amountMinor > STEP_UP_THRESHOLD_MINOR

    fun requiresStepUp(amount: Double): Boolean = requiresStepUp(toMinorUnits(amount))

    /**
     * Evaluates deterministic fraud/risk flags for an outgoing payout or transfer.
     *
     * @param amountMinor Amount in minor units (e.g. cents).
     * @param recentTransferTimestampsMs Timestamps of prior transfers/payouts (excluding the current one).
     * @param nowMs Current epoch timestamp in milliseconds.
     * @param currency Currency code for human-readable audit summaries.
     */
    fun evaluateFlags(
        amountMinor: Long,
        recentTransferTimestampsMs: List<Long>,
        nowMs: Long = System.currentTimeMillis(),
        currency: String = "EUR"
    ): List<TransactionRiskFlag> {
        val flags = mutableListOf<TransactionRiskFlag>()
        val windowStart = nowMs - VELOCITY_WINDOW_MS
        val countInWindow = recentTransferTimestampsMs.count { it in windowStart..nowMs } + 1

        if (amountMinor > LARGE_AMOUNT_THRESHOLD_MINOR) {
            val formatted = String.format(java.util.Locale.US, "%.2f", amountMinor / 100.0)
            flags += TransactionRiskFlag(
                rule = RiskRule.LARGE_AMOUNT,
                summary = "Large payout flagged ($currency $formatted > 5,000.00)",
                details = "Rule 'large_amount' triggered because outgoing amount ($currency $formatted) exceeds the 5,000.00 review threshold."
            )
        }

        if (countInWindow >= VELOCITY_FLAG_COUNT) {
            flags += TransactionRiskFlag(
                rule = RiskRule.VELOCITY,
                summary = "Velocity rule flagged ($countInWindow transfers in 10 min)",
                details = "Rule 'velocity' triggered on transfer #$countInWindow within the rolling 10-minute window (limit: ${VELOCITY_FLAG_COUNT - 1})."
            )
        }

        return flags
    }

    /**
     * Overload accepting the total count including the current transfer directly.
     */
    fun evaluateFlags(
        amountMinor: Long,
        totalTransfersInWindowIncludingCurrent: Int,
        currency: String = "EUR"
    ): List<TransactionRiskFlag> {
        val flags = mutableListOf<TransactionRiskFlag>()
        if (amountMinor > LARGE_AMOUNT_THRESHOLD_MINOR) {
            val formatted = String.format(java.util.Locale.US, "%.2f", amountMinor / 100.0)
            flags += TransactionRiskFlag(
                rule = RiskRule.LARGE_AMOUNT,
                summary = "Large payout flagged ($currency $formatted > 5,000.00)",
                details = "Rule 'large_amount' triggered because outgoing amount ($currency $formatted) exceeds the 5,000.00 review threshold."
            )
        }
        if (totalTransfersInWindowIncludingCurrent >= VELOCITY_FLAG_COUNT) {
            flags += TransactionRiskFlag(
                rule = RiskRule.VELOCITY,
                summary = "Velocity rule flagged ($totalTransfersInWindowIncludingCurrent transfers in 10 min)",
                details = "Rule 'velocity' triggered on transfer #$totalTransfersInWindowIncludingCurrent within the rolling 10-minute window (limit: ${VELOCITY_FLAG_COUNT - 1})."
            )
        }
        return flags
    }
}
