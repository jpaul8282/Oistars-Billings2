package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import com.example.data.model.Order
import kotlinx.coroutines.CoroutineScope

@Database(
    entities = [
        ClientEntity::class,
        InvoiceEntity::class,
        SubscriptionEntity::class,
        PaymentEntity::class,
        PayoutEntity::class,
        Order::class,
        ExpenseEntity::class,
        WalletEntity::class,
        BotConfigEntity::class,
        BotOrderEntity::class,
        BotPositionEntity::class
    ],
    version = 10,
    exportSchema = false
)
@TypeConverters(StringListConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun clientDao(): ClientDao
    abstract fun invoiceDao(): InvoiceDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun paymentDao(): PaymentDao
    abstract fun payoutDao(): PayoutDao
    abstract fun orderDao(): OrderDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun walletDao(): WalletDao
    abstract fun botConfigDao(): BotConfigDao
    abstract fun botOrderDao(): BotOrderDao
    abstract fun botPositionDao(): BotPositionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePayoutsTableExists(db)
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePayoutsTableExists(db)
                ensureOrdersTableExists(db)
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePayoutsTableExists(db)
                ensureOrdersTableExists(db)
                ensureColumnExists(db, "payouts", "stripePayoutId", "TEXT")
                ensureColumnExists(db, "payouts", "stripeBalanceTxId", "TEXT")
                ensureColumnExists(db, "payouts", "stripeArrivalDate", "INTEGER")
                ensureColumnExists(db, "payouts", "providerRail", "TEXT NOT NULL DEFAULT 'STRIPE'")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePayoutsTableExists(db)
                ensureOrdersTableExists(db)
                ensureColumnExists(db, "payouts", "stripePayoutId", "TEXT")
                ensureColumnExists(db, "payouts", "stripeBalanceTxId", "TEXT")
                ensureColumnExists(db, "payouts", "stripeArrivalDate", "INTEGER")
                ensureColumnExists(db, "payouts", "stripeDestinationBankId", "TEXT")
                ensureColumnExists(db, "payouts", "ingTransactionId", "TEXT")
                ensureColumnExists(db, "payouts", "providerRail", "TEXT NOT NULL DEFAULT 'STRIPE'")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePayoutsTableExists(db)
                ensureOrdersTableExists(db)
                ensureExpensesTableExists(db)
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePayoutsTableExists(db)
                ensureOrdersTableExists(db)
                ensureExpensesTableExists(db)
                ensureTradingTablesExist(db)
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePayoutsTableExists(db)
                ensureOrdersTableExists(db)
                ensureExpensesTableExists(db)
                ensureTradingTablesExist(db)
                ensureColumnExists(db, "bot_configs", "signalAlertsEnabled", "INTEGER NOT NULL DEFAULT 0")
                ensureColumnExists(db, "bot_configs", "kycLegalName", "TEXT NOT NULL DEFAULT ''")
                ensureColumnExists(db, "bot_configs", "kycCountryCode", "TEXT NOT NULL DEFAULT 'NL'")
                ensureColumnExists(db, "bot_configs", "kycDocType", "TEXT NOT NULL DEFAULT 'Passport'")
                ensureColumnExists(db, "bot_configs", "kycRefId", "TEXT NOT NULL DEFAULT ''")
                ensureColumnExists(db, "bot_configs", "kycSubmittedAt", "INTEGER NOT NULL DEFAULT 0")
                ensureColumnExists(db, "bot_orders", "realizedPnl", "REAL NOT NULL DEFAULT 0.0")
                ensureBotPositionsTableExists(db)
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePayoutsTableExists(db)
                ensureOrdersTableExists(db)
                ensureExpensesTableExists(db)
                ensureTradingTablesExist(db)
                ensureColumnExists(db, "bot_configs", "strategyPreset", "TEXT NOT NULL DEFAULT 'BALANCED'")
                ensureColumnExists(db, "bot_configs", "stopLossPercent", "REAL NOT NULL DEFAULT 2.5")
                ensureColumnExists(db, "bot_configs", "takeProfitPercent", "REAL NOT NULL DEFAULT 5.0")
                ensureColumnExists(db, "bot_positions", "stopLossPrice", "REAL")
                ensureColumnExists(db, "bot_positions", "takeProfitPrice", "REAL")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensurePayoutsTableExists(db)
                ensureOrdersTableExists(db)
                ensureExpensesTableExists(db)
                ensureTradingTablesExist(db)
                ensureColumnExists(db, "expenses", "receiptImagePath", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val ALL_MIGRATIONS = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10
        )

        private fun ensureBotPositionsTableExists(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `bot_positions` (
                    `id` TEXT NOT NULL,
                    `mode` TEXT NOT NULL,
                    `symbol` TEXT NOT NULL,
                    `side` TEXT NOT NULL,
                    `qty` REAL NOT NULL,
                    `entryPrice` REAL NOT NULL,
                    `notionalAmount` REAL NOT NULL,
                    `quoteCurrency` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `exitPrice` REAL,
                    `realizedPnl` REAL NOT NULL,
                    `openedAt` INTEGER NOT NULL,
                    `closedAt` INTEGER,
                    `stopLossPrice` REAL,
                    `takeProfitPrice` REAL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
        }

        private fun ensureTradingTablesExist(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `trading_wallets` (
                    `id` TEXT NOT NULL,
                    `mode` TEXT NOT NULL,
                    `currency` TEXT NOT NULL,
                    `availableBalance` REAL NOT NULL,
                    `lockedBalance` REAL NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `bot_configs` (
                    `id` TEXT NOT NULL,
                    `enabled` INTEGER NOT NULL,
                    `killSwitch` INTEGER NOT NULL,
                    `symbol` TEXT NOT NULL,
                    `maxOrderAmount` REAL NOT NULL,
                    `maxDailyLoss` REAL NOT NULL,
                    `minConfidence` REAL NOT NULL,
                    `activeMode` TEXT NOT NULL,
                    `targetCurrency` TEXT NOT NULL,
                    `kycStatus` TEXT NOT NULL,
                    `signalAlertsEnabled` INTEGER NOT NULL DEFAULT 0,
                    `kycLegalName` TEXT NOT NULL DEFAULT '',
                    `kycCountryCode` TEXT NOT NULL DEFAULT 'NL',
                    `kycDocType` TEXT NOT NULL DEFAULT 'Passport',
                    `kycRefId` TEXT NOT NULL DEFAULT '',
                    `kycSubmittedAt` INTEGER NOT NULL DEFAULT 0,
                    `strategyPreset` TEXT NOT NULL DEFAULT 'BALANCED',
                    `stopLossPercent` REAL NOT NULL DEFAULT 2.5,
                    `takeProfitPercent` REAL NOT NULL DEFAULT 5.0,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `bot_orders` (
                    `id` TEXT NOT NULL,
                    `mode` TEXT NOT NULL,
                    `symbol` TEXT NOT NULL,
                    `side` TEXT NOT NULL,
                    `qty` REAL NOT NULL,
                    `price` REAL NOT NULL,
                    `notionalAmount` REAL NOT NULL,
                    `status` TEXT NOT NULL,
                    `signalConfidence` REAL NOT NULL,
                    `brokerOrderId` TEXT NOT NULL,
                    `realizedPnl` REAL NOT NULL DEFAULT 0.0,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            ensureBotPositionsTableExists(db)
        }

        private fun ensureExpensesTableExists(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `expenses` (
                    `id` TEXT NOT NULL,
                    `vendorName` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `netAmount` REAL NOT NULL,
                    `vatRate` REAL NOT NULL,
                    `vatAmount` REAL NOT NULL,
                    `grossAmount` REAL NOT NULL,
                    `currency` TEXT NOT NULL,
                    `expenseDate` INTEGER NOT NULL,
                    `receiptRef` TEXT NOT NULL,
                    `receiptImagePath` TEXT NOT NULL DEFAULT '',
                    `notes` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
        }

        private fun ensurePayoutsTableExists(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `payouts` (
                    `id` TEXT NOT NULL,
                    `ownerId` TEXT NOT NULL,
                    `ownerName` TEXT NOT NULL,
                    `amount` REAL NOT NULL,
                    `currency` TEXT NOT NULL,
                    `fee` REAL NOT NULL,
                    `netAmount` REAL NOT NULL,
                    `status` TEXT NOT NULL,
                    `destinationBank` TEXT NOT NULL,
                    `destinationIban` TEXT NOT NULL,
                    `destinationBic` TEXT NOT NULL,
                    `payoutSpeed` TEXT NOT NULL,
                    `reference` TEXT NOT NULL,
                    `initiatedAt` INTEGER NOT NULL,
                    `estimatedArrivalAt` INTEGER NOT NULL,
                    `completedAt` INTEGER,
                    `notes` TEXT NOT NULL,
                    `stripePayoutId` TEXT,
                    `stripeBalanceTxId` TEXT,
                    `stripeArrivalDate` INTEGER,
                    `stripeDestinationBankId` TEXT,
                    `ingTransactionId` TEXT,
                    `providerRail` TEXT NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
        }

        private fun ensureOrdersTableExists(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `orders` (
                    `id` TEXT NOT NULL,
                    `clientID` TEXT NOT NULL,
                    `productIDs` TEXT NOT NULL,
                    `amount` REAL NOT NULL,
                    `status` TEXT NOT NULL,
                    `timestamp` INTEGER NOT NULL,
                    `invoiceId` TEXT,
                    `shippingAddress` TEXT NOT NULL,
                    `customerEmail` TEXT NOT NULL,
                    `customerName` TEXT NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
        }

        private fun ensureColumnExists(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String,
            columnDefinition: String
        ) {
            val existingColumns = mutableSetOf<String>()
            db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) {
                        existingColumns.add(cursor.getString(nameIdx))
                    }
                }
            }
            if (!existingColumns.contains(columnName)) {
                db.execSQL("ALTER TABLE `$tableName` ADD COLUMN `$columnName` $columnDefinition")
            }
        }

        fun getDatabase(context: Context, scope: CoroutineScope): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "oistars_billings_database"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .addCallback(DatabaseCallback(scope))
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class DatabaseCallback(
        @Suppress("unused") private val scope: CoroutineScope
    ) : RoomDatabase.Callback() {
        // Fresh installations start clean without hardcoded demo clients, invoices, payouts, or orders.
    }
}
