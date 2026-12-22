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
        Order::class
    ],
    version = 5,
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

        val ALL_MIGRATIONS = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5
        )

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
