package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.BillingInterval
import com.example.data.model.InvoiceItem
import com.example.data.model.InvoiceItemSerializer
import com.example.data.model.InvoiceStatus
import com.example.data.model.SubscriptionStatus

@Entity(tableName = "clients")
data class ClientEntity(
    @PrimaryKey
    val id: String = "CLI-${System.currentTimeMillis() % 100000}",
    val name: String,
    val contactPerson: String = "",
    val email: String = "",
    val phone: String = "",
    val taxNumber: String = "", // VAT / Tax ID
    val address: String = "",
    val country: String = "Netherlands",
    val currency: String = "EUR",
    val paymentTermsDays: Int = 14,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "invoices")
data class InvoiceEntity(
    @PrimaryKey
    val id: String = "INV-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}",
    val clientId: String,
    val clientName: String,
    val clientEmail: String = "",
    val status: String = InvoiceStatus.PENDING.name, // PAID, PENDING, OVERDUE, DRAFT
    val issueDate: Long = System.currentTimeMillis(),
    val dueDate: Long = System.currentTimeMillis() + (14L * 24 * 60 * 60 * 1000),
    val currency: String = "EUR",
    val itemsJson: String = "[]",
    val subtotal: Double = 0.0,
    val taxTotal: Double = 0.0,
    val discountTotal: Double = 0.0,
    val totalAmount: Double = 0.0,
    val amountPaid: Double = 0.0,
    val paymentTerms: String = "Net 14 Days",
    val notes: String = "",
    val paidAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val items: List<InvoiceItem>
        get() = InvoiceItemSerializer.fromJson(itemsJson)

    val invoiceStatus: InvoiceStatus
        get() {
            val s = InvoiceStatus.fromString(status)
            if (s == InvoiceStatus.PENDING && dueDate < System.currentTimeMillis() && amountPaid < totalAmount) {
                return InvoiceStatus.OVERDUE
            }
            return s
        }

    val balanceDue: Double
        get() = (totalAmount - amountPaid).coerceAtLeast(0.0)
}

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey
    val id: String = "SUB-${System.currentTimeMillis() % 100000}",
    val clientId: String,
    val clientName: String,
    val planName: String,
    val amount: Double,
    val currency: String = "EUR",
    val interval: String = BillingInterval.MONTHLY.name,
    val status: String = SubscriptionStatus.ACTIVE.name,
    val nextBillingDate: Long = System.currentTimeMillis() + (30L * 24 * 60 * 60 * 1000),
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val subscriptionStatus: SubscriptionStatus
        get() = SubscriptionStatus.fromString(status)

    val billingInterval: BillingInterval
        get() = BillingInterval.fromString(interval)
}

@Entity(tableName = "payments")
data class PaymentEntity(
    @PrimaryKey
    val id: String = "PAY-${System.currentTimeMillis() % 100000}",
    val invoiceId: String,
    val clientName: String,
    val amount: Double,
    val currency: String = "EUR",
    val paymentMethod: String = "Bank Transfer (SEPA)", // iDEAL, Credit Card, Bank Transfer, Stripe, PayPal
    val transactionRef: String = "",
    val paymentDate: Long = System.currentTimeMillis(),
    val notes: String = ""
)

enum class PayoutStatus(val label: String) {
    COMPLETED("Completed"),
    PROCESSING("In Transit"),
    SCHEDULED("Scheduled"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromString(value: String): PayoutStatus {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: COMPLETED
        }
    }
}

enum class PayoutSpeed(val label: String, val feeEuro: Double, val etaDescription: String) {
    STRIPE_INSTANT("Stripe Instant Payout", 0.0, "Real-time debit/SEPA payout via Stripe Payouts API"),
    STRIPE_STANDARD("Stripe Standard SEPA", 0.0, "1-2 business days via Stripe Treasury"),
    ING_SEPA_INSTANT("ING Bank Direct SEPA", 0.0, "Direct SEPA Credit Transfer via ING Open Banking API"),
    WERO_INSTANT("Wero Instant Wire", 0.0, "Real-time (< 5s) via European Payments Initiative"),
    INSTANT("Instant SEPA", 0.0, "Within minutes"),
    STANDARD("Standard SEPA", 0.0, "1-2 business days");

    companion object {
        fun fromString(value: String): PayoutSpeed {
            return entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: STRIPE_INSTANT
        }
    }
}

@Entity(tableName = "payouts")
data class PayoutEntity(
    @PrimaryKey
    val id: String = "PO-${(System.currentTimeMillis() % 1000000).toString().padStart(6, '0')}",
    val ownerId: String = "jurgen-westerveld",
    val ownerName: String = "Jurgen Paul Westerveld",
    val amount: Double,
    val currency: String = "EUR",
    val fee: Double = 0.0,
    val netAmount: Double = amount - fee,
    val status: String = PayoutStatus.COMPLETED.name,
    val destinationBank: String = "ING Bank N.V.",
    val destinationIban: String = "NL43 INGB 0006 3721 46",
    val destinationBic: String = "INGBNL2A",
    val payoutSpeed: String = PayoutSpeed.STRIPE_INSTANT.name,
    val reference: String = "Owner Draw / Profit Distribution",
    val initiatedAt: Long = System.currentTimeMillis(),
    val estimatedArrivalAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = System.currentTimeMillis(),
    val notes: String = "",
    val stripePayoutId: String? = null,
    val stripeBalanceTxId: String? = null,
    val stripeArrivalDate: Long? = null,
    val stripeDestinationBankId: String? = null,
    val ingTransactionId: String? = null,
    val providerRail: String = "STRIPE"
) {
    val payoutStatus: PayoutStatus
        get() = PayoutStatus.fromString(status)

    val speed: PayoutSpeed
        get() = PayoutSpeed.fromString(payoutSpeed)

    val isStripePayout: Boolean
        get() = providerRail.equals("STRIPE", ignoreCase = true) ||
            !stripePayoutId.isNullOrBlank() ||
            payoutSpeed.startsWith("STRIPE_", ignoreCase = true)

    val isIngPayout: Boolean
        get() = providerRail.equals("ING", ignoreCase = true) ||
            !ingTransactionId.isNullOrBlank() ||
            payoutSpeed.startsWith("ING_", ignoreCase = true)
}

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey
    val id: String = "EXP-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}",
    val vendorName: String,
    val category: String = com.example.data.model.ExpenseCategory.SOFTWARE.name,
    val description: String = "",
    val netAmount: Double = 0.0,
    val vatRate: Double = 21.0,
    val vatAmount: Double = netAmount * (vatRate / 100.0),
    val grossAmount: Double = netAmount + vatAmount,
    val currency: String = "EUR",
    val expenseDate: Long = System.currentTimeMillis(),
    val receiptRef: String = "",
    val receiptImagePath: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val expenseCategory: com.example.data.model.ExpenseCategory
        get() = com.example.data.model.ExpenseCategory.fromString(category)
}

@Entity(tableName = "trading_wallets")
data class WalletEntity(
    @PrimaryKey
    val id: String, // "${mode}_${currency}" enforces unique (mode, currency) isolation
    val mode: String = "PAPER", // PAPER or LIVE
    val currency: String = "EUR", // EUR, USD, GBP, USDC
    val availableBalance: Double = 0.0,
    val lockedBalance: Double = 0.0,
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        fun key(mode: String, currency: String): String =
            "${mode.trim().uppercase()}_${currency.trim().uppercase()}"
    }
}

@Entity(tableName = "bot_configs")
data class BotConfigEntity(
    @PrimaryKey
    val id: String = "default",
    val enabled: Boolean = false,
    val killSwitch: Boolean = false,
    val symbol: String = "BTC/USDT",
    val maxOrderAmount: Double = 100.0,
    val maxDailyLoss: Double = 250.0,
    val minConfidence: Double = 0.72,
    val activeMode: String = "PAPER",
    val targetCurrency: String = "EUR",
    val kycStatus: String = "UNVERIFIED", // UNVERIFIED, PENDING, VERIFIED, REJECTED
    val signalAlertsEnabled: Boolean = false,
    val kycLegalName: String = "",
    val kycCountryCode: String = "NL",
    val kycDocType: String = "Passport",
    val kycRefId: String = "",
    val kycSubmittedAt: Long = 0L,
    val strategyPreset: String = "BALANCED",
    val stopLossPercent: Double = 2.5,
    val takeProfitPercent: Double = 5.0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "bot_orders")
data class BotOrderEntity(
    @PrimaryKey
    val id: String,
    val mode: String = "PAPER",
    val symbol: String = "BTC/USDT",
    val side: String = "BUY", // BUY or SELL
    val qty: Double = 0.0,
    val price: Double = 0.0,
    val notionalAmount: Double = 0.0,
    val status: String = "FILLED",
    val signalConfidence: Double = 0.0,
    val brokerOrderId: String = "",
    val realizedPnl: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "bot_positions")
data class BotPositionEntity(
    @PrimaryKey
    val id: String,
    val mode: String = "PAPER", // PAPER or LIVE
    val symbol: String = "BTC/USDT",
    val side: String = "BUY", // BUY (long) or SELL (short)
    val qty: Double = 0.0,
    val entryPrice: Double = 0.0,
    val notionalAmount: Double = 0.0,
    val quoteCurrency: String = "USDC",
    val status: String = "OPEN", // OPEN or CLOSED
    val exitPrice: Double? = null,
    val realizedPnl: Double = 0.0,
    val openedAt: Long = System.currentTimeMillis(),
    val closedAt: Long? = null,
    val stopLossPrice: Double? = null,
    val takeProfitPrice: Double? = null
)
