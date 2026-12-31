package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.BotConfigEntity
import com.example.data.local.BotOrderEntity
import com.example.data.local.BotPositionEntity
import com.example.data.local.ClientEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PayoutEntity
import com.example.data.local.SecureFieldCipher
import com.example.data.local.SubscriptionEntity
import com.example.data.local.WalletEntity
import com.example.data.model.InvoiceItem
import com.example.data.model.InvoiceItemSerializer
import com.example.data.model.InvoiceStatus
import kotlinx.coroutines.flow.Flow

class BillingRepository(private val database: AppDatabase) {
    private val clientDao = database.clientDao()
    private val invoiceDao = database.invoiceDao()
    private val subscriptionDao = database.subscriptionDao()
    private val paymentDao = database.paymentDao()
    private val payoutDao = database.payoutDao()
    private val expenseDao = database.expenseDao()
    private val walletDao = database.walletDao()
    private val botConfigDao = database.botConfigDao()
    private val botOrderDao = database.botOrderDao()
    private val botPositionDao = database.botPositionDao()

    // --- Clients ---
    val allClients: Flow<List<ClientEntity>> = clientDao.getAllClients()

    suspend fun getClientById(id: String): ClientEntity? = clientDao.getClientById(id)

    suspend fun saveClient(client: ClientEntity) {
        clientDao.insertClient(client)
    }

    suspend fun updateClient(client: ClientEntity) {
        clientDao.updateClient(client)
    }

    suspend fun deleteClient(client: ClientEntity) {
        clientDao.deleteClient(client)
    }

    // --- Invoices ---
    val allInvoices: Flow<List<InvoiceEntity>> = invoiceDao.getAllInvoices()

    suspend fun getInvoiceById(id: String): InvoiceEntity? = invoiceDao.getInvoiceById(id)

    suspend fun saveInvoice(invoice: InvoiceEntity) {
        invoiceDao.insertInvoice(invoice)
    }

    suspend fun updateInvoice(invoice: InvoiceEntity) {
        invoiceDao.updateInvoice(invoice)
    }

    suspend fun deleteInvoice(invoice: InvoiceEntity) {
        invoiceDao.deleteInvoice(invoice)
    }

    suspend fun recordPayment(
        invoice: InvoiceEntity,
        paymentAmount: Double,
        paymentMethod: String,
        transactionRef: String,
        notes: String
    ) {
        val newAmountPaid = invoice.amountPaid + paymentAmount
        val isFullyPaid = newAmountPaid >= invoice.totalAmount - 0.01
        val newStatus = if (isFullyPaid) InvoiceStatus.PAID.name else InvoiceStatus.PENDING.name
        val paidTimestamp = if (isFullyPaid) System.currentTimeMillis() else invoice.paidAt

        // 1. Update Invoice status & amountPaid
        invoiceDao.updateInvoicePaymentStatus(
            invoiceId = invoice.id,
            status = newStatus,
            paidAt = paidTimestamp,
            amountPaid = newAmountPaid
        )

        // 2. Insert Payment Record
        val payment = PaymentEntity(
            id = "PAY-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}",
            invoiceId = invoice.id,
            clientName = invoice.clientName,
            amount = paymentAmount,
            currency = invoice.currency,
            paymentMethod = paymentMethod,
            transactionRef = transactionRef.ifBlank { "TRX-${System.currentTimeMillis() % 1000000}" },
            paymentDate = System.currentTimeMillis(),
            notes = notes
        )
        paymentDao.insertPayment(payment)
    }

    suspend fun markInvoiceAsPaid(invoice: InvoiceEntity) {
        val remaining = (invoice.totalAmount - invoice.amountPaid).coerceAtLeast(0.0)
        if (remaining > 0) {
            recordPayment(
                invoice = invoice,
                paymentAmount = remaining,
                paymentMethod = "Manual Mark as Paid",
                transactionRef = "MANUAL-${System.currentTimeMillis() % 10000}",
                notes = "Marked as fully settled directly in dashboard"
            )
        } else {
            invoiceDao.updateInvoicePaymentStatus(
                invoiceId = invoice.id,
                status = InvoiceStatus.PAID.name,
                paidAt = System.currentTimeMillis(),
                amountPaid = invoice.totalAmount
            )
        }
    }

    // --- Subscriptions ---
    val allSubscriptions: Flow<List<SubscriptionEntity>> = subscriptionDao.getAllSubscriptions()

    suspend fun saveSubscription(subscription: SubscriptionEntity) {
        subscriptionDao.insertSubscription(subscription)
    }

    suspend fun updateSubscription(subscription: SubscriptionEntity) {
        subscriptionDao.updateSubscription(subscription)
    }

    suspend fun deleteSubscription(subscription: SubscriptionEntity) {
        subscriptionDao.deleteSubscription(subscription)
    }

    suspend fun generateInvoiceFromSubscription(subscription: SubscriptionEntity): InvoiceEntity {
        val items = listOf(
            InvoiceItem(
                description = "${subscription.planName} (${subscription.billingInterval.label} Retainer)",
                quantity = 1.0,
                unitPrice = subscription.amount,
                taxRate = 21.0
            )
        )
        val subtotal = items.sumOf { it.subtotal }
        val tax = items.sumOf { it.taxAmount }
        val total = subtotal + tax

        val client = clientDao.getClientById(subscription.clientId)
        val days = client?.paymentTermsDays ?: 14
        val now = System.currentTimeMillis()

        val invoice = InvoiceEntity(
            id = "INV-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}",
            clientId = subscription.clientId,
            clientName = subscription.clientName,
            clientEmail = client?.email ?: "",
            status = InvoiceStatus.PENDING.name,
            issueDate = now,
            dueDate = now + (days.toLong() * 24 * 60 * 60 * 1000),
            currency = subscription.currency,
            itemsJson = InvoiceItemSerializer.toJson(items),
            subtotal = subtotal,
            taxTotal = tax,
            discountTotal = 0.0,
            totalAmount = total,
            amountPaid = 0.0,
            paymentTerms = "Net $days Days",
            notes = "Auto-generated recurring subscription billing for plan: ${subscription.planName}.",
            paidAt = null,
            createdAt = now
        )

        invoiceDao.insertInvoice(invoice)

        // Advance next billing date
        val advanceMs = subscription.billingInterval.months * 30L * 24 * 60 * 60 * 1000
        val updatedSub = subscription.copy(nextBillingDate = subscription.nextBillingDate + advanceMs)
        subscriptionDao.updateSubscription(updatedSub)

        return invoice
    }

    // --- Payments ---
    val allPayments: Flow<List<PaymentEntity>> = paymentDao.getAllPayments()

    suspend fun savePayment(payment: PaymentEntity) {
        paymentDao.insertPayment(payment)
    }

    // --- Owner Payouts (IBAN protected at rest via Android Keystore AES-256-GCM) ---
    val allPayouts: Flow<List<PayoutEntity>> = payoutDao.getAllPayouts().let { flow ->
        kotlinx.coroutines.flow.flow {
            flow.collect { list ->
                emit(list.map { decryptPayoutFields(it) })
            }
        }
    }

    suspend fun getPayoutById(id: String): PayoutEntity? =
        payoutDao.getPayoutById(id)?.let { decryptPayoutFields(it) }

    suspend fun savePayout(payout: PayoutEntity) {
        payoutDao.insertPayout(encryptPayoutFields(payout))
    }

    suspend fun updatePayout(payout: PayoutEntity) {
        payoutDao.updatePayout(encryptPayoutFields(payout))
    }

    suspend fun updatePayoutStatus(id: String, status: String) {
        payoutDao.updatePayoutStatus(id, status)
    }

    suspend fun deletePayout(payout: PayoutEntity) {
        payoutDao.deletePayout(payout)
    }

    // --- Expenses (input VAT / voorbelasting) ---
    val allExpenses: Flow<List<ExpenseEntity>> = expenseDao.getAllExpenses()

    suspend fun saveExpense(expense: ExpenseEntity) {
        expenseDao.insertExpense(expense)
    }

    suspend fun updateExpense(expense: ExpenseEntity) {
        expenseDao.updateExpense(expense)
    }

    suspend fun deleteExpense(expense: ExpenseEntity) {
        expenseDao.deleteExpense(expense)
    }

    // --- Neural Trading & Banking Bot (strictly isolated PAPER vs LIVE) ---
    val allTradingWallets: Flow<List<WalletEntity>> = walletDao.getAllWallets()
    val botConfig: Flow<BotConfigEntity?> = botConfigDao.observeConfig()
    val allBotOrders: Flow<List<BotOrderEntity>> = botOrderDao.getAllOrders()
    val allBotPositions: Flow<List<BotPositionEntity>> = botPositionDao.getAllPositions()

    suspend fun ensureDefaultTradingState() {
        val now = System.currentTimeMillis()
        if (botConfigDao.getConfigOnce() == null) {
            botConfigDao.upsertConfig(BotConfigEntity(updatedAt = now))
        }
        val defaults = listOf(
            // Simulated PAPER starting balances (clearly labeled as PAPER in UI)
            WalletEntity(WalletEntity.key("PAPER", "EUR"), "PAPER", "EUR", 10_000.0, 0.0, now),
            WalletEntity(WalletEntity.key("PAPER", "USD"), "PAPER", "USD", 10_000.0, 0.0, now),
            WalletEntity(WalletEntity.key("PAPER", "GBP"), "PAPER", "GBP", 5_000.0, 0.0, now),
            WalletEntity(WalletEntity.key("PAPER", "USDC"), "PAPER", "USDC", 2_500.0, 0.0, now),
            // LIVE wallets ALWAYS start at zero — never fabricated
            WalletEntity(WalletEntity.key("LIVE", "EUR"), "LIVE", "EUR", 0.0, 0.0, now),
            WalletEntity(WalletEntity.key("LIVE", "USD"), "LIVE", "USD", 0.0, 0.0, now),
            WalletEntity(WalletEntity.key("LIVE", "GBP"), "LIVE", "GBP", 0.0, 0.0, now),
            WalletEntity(WalletEntity.key("LIVE", "USDC"), "LIVE", "USDC", 0.0, 0.0, now)
        )
        walletDao.insertWalletsIfAbsent(defaults)
    }

    suspend fun getWallet(mode: String, currency: String): WalletEntity? =
        walletDao.getWalletById(WalletEntity.key(mode, currency))

    suspend fun creditWallet(mode: String, currency: String, amount: Double): Boolean {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) return false
        val normalizedMode = mode.trim().uppercase()
        val normalizedCurrency = currency.trim().uppercase()
        val id = WalletEntity.key(normalizedMode, normalizedCurrency)
        val now = System.currentTimeMillis()
        val existing = walletDao.getWalletById(id)
        if (existing == null) {
            walletDao.upsertWallet(
                WalletEntity(
                    id = id,
                    mode = normalizedMode,
                    currency = normalizedCurrency,
                    availableBalance = amount,
                    lockedBalance = 0.0,
                    updatedAt = now
                )
            )
            return true
        }
        return walletDao.creditAvailable(id, amount, now) > 0
    }

    suspend fun debitWalletAtomic(mode: String, currency: String, amount: Double): Boolean {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) return false
        val id = WalletEntity.key(mode, currency)
        return walletDao.debitAvailableAtomic(id, amount, System.currentTimeMillis()) > 0
    }

    suspend fun lockWalletFundsAtomic(mode: String, currency: String, amount: Double): Boolean {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) return false
        val id = WalletEntity.key(mode, currency)
        return walletDao.lockFundsAtomic(id, amount, System.currentTimeMillis()) > 0
    }

    suspend fun consumeLockedFundsAtomic(mode: String, currency: String, amount: Double): Boolean {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) return false
        val id = WalletEntity.key(mode, currency)
        return walletDao.consumeLockedAtomic(id, amount, System.currentTimeMillis()) > 0
    }

    suspend fun releaseLockedFundsAtomic(mode: String, currency: String, amount: Double): Boolean {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) return false
        val id = WalletEntity.key(mode, currency)
        return walletDao.releaseLockedAtomic(id, amount, System.currentTimeMillis()) > 0
    }

    suspend fun resetPaperWallets() {
        val now = System.currentTimeMillis()
        listOf(
            WalletEntity(WalletEntity.key("PAPER", "EUR"), "PAPER", "EUR", 10_000.0, 0.0, now),
            WalletEntity(WalletEntity.key("PAPER", "USD"), "PAPER", "USD", 10_000.0, 0.0, now),
            WalletEntity(WalletEntity.key("PAPER", "GBP"), "PAPER", "GBP", 5_000.0, 0.0, now),
            WalletEntity(WalletEntity.key("PAPER", "USDC"), "PAPER", "USDC", 2_500.0, 0.0, now)
        ).forEach { walletDao.upsertWallet(it) }
        botOrderDao.clearOrdersForMode("PAPER")
        botPositionDao.clearPositionsForMode("PAPER")
    }

    suspend fun convertWalletFxAtomic(
        mode: String,
        fromCurrency: String,
        toCurrency: String,
        fromAmount: Double,
        toAmount: Double
    ): Boolean {
        if (fromAmount <= 0.0 || toAmount <= 0.0) return false
        if (fromAmount.isNaN() || toAmount.isNaN() || fromAmount.isInfinite() || toAmount.isInfinite()) return false
        val normMode = mode.trim().uppercase()
        val normFrom = fromCurrency.trim().uppercase()
        val normTo = toCurrency.trim().uppercase()
        if (normFrom == normTo) return false
        val fromId = WalletEntity.key(normMode, normFrom)
        val toId = WalletEntity.key(normMode, normTo)
        val now = System.currentTimeMillis()

        return database.withTransaction {
            val debited = walletDao.debitAvailableAtomic(fromId, fromAmount, now)
            if (debited <= 0) return@withTransaction false
            val target = walletDao.getWalletById(toId)
            if (target == null) {
                walletDao.upsertWallet(
                    WalletEntity(toId, normMode, normTo, toAmount, 0.0, now)
                )
            } else {
                walletDao.creditAvailable(toId, toAmount, now)
            }
            true
        }
    }

    suspend fun getBotConfigOnce(): BotConfigEntity =
        botConfigDao.getConfigOnce() ?: BotConfigEntity().also { botConfigDao.upsertConfig(it) }

    suspend fun saveBotConfig(config: BotConfigEntity) {
        botConfigDao.upsertConfig(config.copy(id = "default", updatedAt = System.currentTimeMillis()))
    }

    suspend fun saveBotOrder(order: BotOrderEntity) {
        botOrderDao.insertOrder(order)
    }

    suspend fun saveBotPosition(position: BotPositionEntity) {
        botPositionDao.insertPosition(position)
    }

    suspend fun getAllBotPositionsOnce(): List<BotPositionEntity> =
        botPositionDao.getAllPositionsOnce()

    suspend fun closePaperPositionAtomic(
        position: BotPositionEntity,
        exitPrice: Double,
        realizedPnl: Double,
        settlementOrder: BotOrderEntity
    ): Boolean {
        if (!position.status.equals("OPEN", ignoreCase = true)) return false
        val now = System.currentTimeMillis()
        val proceeds = (position.notionalAmount + realizedPnl).coerceAtLeast(0.0)
        val walletId = WalletEntity.key(position.mode, position.quoteCurrency)
        return database.withTransaction {
            val current = botPositionDao.getPositionById(position.id) ?: return@withTransaction false
            if (!current.status.equals("OPEN", ignoreCase = true)) return@withTransaction false
            botPositionDao.updatePosition(
                current.copy(
                    status = "CLOSED",
                    exitPrice = exitPrice,
                    realizedPnl = realizedPnl,
                    closedAt = now
                )
            )
            botOrderDao.insertOrder(settlementOrder.copy(realizedPnl = realizedPnl))
            if (proceeds > 0.0) {
                val target = walletDao.getWalletById(walletId)
                if (target == null) {
                    walletDao.upsertWallet(
                        WalletEntity(walletId, position.mode, position.quoteCurrency, proceeds, 0.0, now)
                    )
                } else {
                    walletDao.creditAvailable(walletId, proceeds, now)
                }
            }
            true
        }
    }

    private fun encryptPayoutFields(payout: PayoutEntity): PayoutEntity =
        payout.copy(destinationIban = SecureFieldCipher.encrypt(payout.destinationIban))

    private fun decryptPayoutFields(payout: PayoutEntity): PayoutEntity =
        payout.copy(destinationIban = SecureFieldCipher.decrypt(payout.destinationIban))
}
