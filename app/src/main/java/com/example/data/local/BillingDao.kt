package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ClientDao {
    @Query("SELECT * FROM clients ORDER BY name ASC")
    fun getAllClients(): Flow<List<ClientEntity>>

    @Query("SELECT * FROM clients ORDER BY name ASC")
    suspend fun getAllClientsOnce(): List<ClientEntity>

    @Query("SELECT * FROM clients WHERE id = :clientId LIMIT 1")
    suspend fun getClientById(clientId: String): ClientEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClient(client: ClientEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClients(clients: List<ClientEntity>)

    @Update
    suspend fun updateClient(client: ClientEntity)

    @Delete
    suspend fun deleteClient(client: ClientEntity)

    @Query("DELETE FROM clients WHERE id = :clientId")
    suspend fun deleteClientById(clientId: String)
}

@Dao
interface InvoiceDao {
    @Query("SELECT * FROM invoices ORDER BY issueDate DESC, createdAt DESC")
    fun getAllInvoices(): Flow<List<InvoiceEntity>>

    @Query("SELECT * FROM invoices ORDER BY issueDate DESC, createdAt DESC")
    suspend fun getAllInvoicesOnce(): List<InvoiceEntity>

    @Query("SELECT * FROM invoices WHERE clientId = :clientId ORDER BY issueDate DESC")
    fun getInvoicesForClient(clientId: String): Flow<List<InvoiceEntity>>

    @Query("SELECT * FROM invoices WHERE id = :invoiceId LIMIT 1")
    suspend fun getInvoiceById(invoiceId: String): InvoiceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoice(invoice: InvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvoices(invoices: List<InvoiceEntity>)

    @Update
    suspend fun updateInvoice(invoice: InvoiceEntity)

    @Delete
    suspend fun deleteInvoice(invoice: InvoiceEntity)

    @Query("DELETE FROM invoices WHERE id = :invoiceId")
    suspend fun deleteInvoiceById(invoiceId: String)

    @Query("UPDATE invoices SET status = :status, paidAt = :paidAt, amountPaid = :amountPaid WHERE id = :invoiceId")
    suspend fun updateInvoicePaymentStatus(invoiceId: String, status: String, paidAt: Long?, amountPaid: Double)
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY nextBillingDate ASC")
    fun getAllSubscriptions(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY nextBillingDate ASC")
    suspend fun getAllSubscriptionsOnce(): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE clientId = :clientId")
    fun getSubscriptionsForClient(clientId: String): Flow<List<SubscriptionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubscription(subscription: SubscriptionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubscriptions(subscriptions: List<SubscriptionEntity>)

    @Update
    suspend fun updateSubscription(subscription: SubscriptionEntity)

    @Delete
    suspend fun deleteSubscription(subscription: SubscriptionEntity)

    @Query("DELETE FROM subscriptions WHERE id = :subscriptionId")
    suspend fun deleteSubscriptionById(subscriptionId: String)
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments ORDER BY paymentDate DESC")
    fun getAllPayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments ORDER BY paymentDate DESC")
    suspend fun getAllPaymentsOnce(): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE invoiceId = :invoiceId ORDER BY paymentDate DESC")
    fun getPaymentsForInvoice(invoiceId: String): Flow<List<PaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(payments: List<PaymentEntity>)

    @Delete
    suspend fun deletePayment(payment: PaymentEntity)
}

@Dao
interface PayoutDao {
    @Query("SELECT * FROM payouts ORDER BY initiatedAt DESC")
    fun getAllPayouts(): Flow<List<PayoutEntity>>

    @Query("SELECT * FROM payouts WHERE id = :id LIMIT 1")
    suspend fun getPayoutById(id: String): PayoutEntity?

    @Query("SELECT * FROM payouts WHERE status = :status ORDER BY initiatedAt DESC")
    fun getPayoutsByStatus(status: String): Flow<List<PayoutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayout(payout: PayoutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayouts(payouts: List<PayoutEntity>)

    @Update
    suspend fun updatePayout(payout: PayoutEntity)

    @Delete
    suspend fun deletePayout(payout: PayoutEntity)

    @Query("UPDATE payouts SET status = :status WHERE id = :id")
    suspend fun updatePayoutStatus(id: String, status: String)

    @Query("SELECT * FROM payouts ORDER BY initiatedAt DESC")
    suspend fun getAllPayoutsOnce(): List<PayoutEntity>

    @Query("DELETE FROM payouts WHERE id = :id")
    suspend fun deletePayoutById(id: String)
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY expenseDate DESC, createdAt DESC")
    fun getAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY expenseDate DESC, createdAt DESC")
    suspend fun getAllExpensesOnce(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: String): ExpenseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenses(expenses: List<ExpenseEntity>)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Delete
    suspend fun deleteExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: String)
}

@Dao
interface WalletDao {
    @Query("SELECT * FROM trading_wallets ORDER BY mode ASC, currency ASC")
    fun getAllWallets(): Flow<List<WalletEntity>>

    @Query("SELECT * FROM trading_wallets WHERE mode = :mode ORDER BY currency ASC")
    fun getWalletsForMode(mode: String): Flow<List<WalletEntity>>

    @Query("SELECT * FROM trading_wallets ORDER BY mode ASC, currency ASC")
    suspend fun getAllWalletsOnce(): List<WalletEntity>

    @Query("SELECT * FROM trading_wallets WHERE id = :id LIMIT 1")
    suspend fun getWalletById(id: String): WalletEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWallet(wallet: WalletEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWalletsIfAbsent(wallets: List<WalletEntity>)

    @Query(
        "UPDATE trading_wallets " +
            "SET availableBalance = availableBalance + :amount, updatedAt = :updatedAt " +
            "WHERE id = :id AND :amount > 0"
    )
    suspend fun creditAvailable(id: String, amount: Double, updatedAt: Long): Int

    @Query(
        "UPDATE trading_wallets " +
            "SET availableBalance = availableBalance - :amount, updatedAt = :updatedAt " +
            "WHERE id = :id AND :amount > 0 AND availableBalance >= :amount"
    )
    suspend fun debitAvailableAtomic(id: String, amount: Double, updatedAt: Long): Int

    @Query(
        "UPDATE trading_wallets " +
            "SET availableBalance = availableBalance - :amount, lockedBalance = lockedBalance + :amount, updatedAt = :updatedAt " +
            "WHERE id = :id AND :amount > 0 AND availableBalance >= :amount"
    )
    suspend fun lockFundsAtomic(id: String, amount: Double, updatedAt: Long): Int

    @Query(
        "UPDATE trading_wallets " +
            "SET lockedBalance = lockedBalance - :amount, updatedAt = :updatedAt " +
            "WHERE id = :id AND :amount > 0 AND lockedBalance >= :amount"
    )
    suspend fun consumeLockedAtomic(id: String, amount: Double, updatedAt: Long): Int

    @Query(
        "UPDATE trading_wallets " +
            "SET lockedBalance = lockedBalance - :amount, availableBalance = availableBalance + :amount, updatedAt = :updatedAt " +
            "WHERE id = :id AND :amount > 0 AND lockedBalance >= :amount"
    )
    suspend fun releaseLockedAtomic(id: String, amount: Double, updatedAt: Long): Int
}

@Dao
interface BotConfigDao {
    @Query("SELECT * FROM bot_configs WHERE id = 'default' LIMIT 1")
    fun observeConfig(): Flow<BotConfigEntity?>

    @Query("SELECT * FROM bot_configs WHERE id = 'default' LIMIT 1")
    suspend fun getConfigOnce(): BotConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: BotConfigEntity)
}

@Dao
interface BotOrderDao {
    @Query("SELECT * FROM bot_orders ORDER BY createdAt DESC")
    fun getAllOrders(): Flow<List<BotOrderEntity>>

    @Query("SELECT * FROM bot_orders WHERE mode = :mode ORDER BY createdAt DESC")
    fun getOrdersForMode(mode: String): Flow<List<BotOrderEntity>>

    @Query("SELECT * FROM bot_orders ORDER BY createdAt DESC")
    suspend fun getAllOrdersOnce(): List<BotOrderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: BotOrderEntity)

    @Query("DELETE FROM bot_orders WHERE mode = :mode")
    suspend fun clearOrdersForMode(mode: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrders(orders: List<BotOrderEntity>)
}

@Dao
interface BotPositionDao {
    @Query("SELECT * FROM bot_positions ORDER BY openedAt DESC")
    fun getAllPositions(): Flow<List<BotPositionEntity>>

    @Query("SELECT * FROM bot_positions ORDER BY openedAt DESC")
    suspend fun getAllPositionsOnce(): List<BotPositionEntity>

    @Query("SELECT * FROM bot_positions WHERE id = :id LIMIT 1")
    suspend fun getPositionById(id: String): BotPositionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPosition(position: BotPositionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPositions(positions: List<BotPositionEntity>)

    @Update
    suspend fun updatePosition(position: BotPositionEntity)

    @Query("DELETE FROM bot_positions WHERE mode = :mode")
    suspend fun clearPositionsForMode(mode: String)
}
