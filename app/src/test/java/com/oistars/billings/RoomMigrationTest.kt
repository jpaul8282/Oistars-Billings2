package com.oistars.billings

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.PayoutEntity
import com.example.data.local.PayoutSpeed
import com.example.data.local.PayoutStatus
import com.example.data.local.SecureFieldCipher
import com.example.data.repository.BillingRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomMigrationTest {

    @Test
    fun `migrating v3 database with legacy payouts preserves existing records without destructive reset`() {
        runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.cacheDir, "migration_v3_test.db")
        if (dbFile.exists()) dbFile.delete()

        // Create a real SQLite v3 file with legacy schema (missing v4/v5 Stripe & ING columns)
        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        rawDb.execSQL(
            """
            CREATE TABLE clients (
                id TEXT NOT NULL PRIMARY KEY,
                name TEXT NOT NULL,
                contactPerson TEXT NOT NULL,
                email TEXT NOT NULL,
                phone TEXT NOT NULL,
                taxNumber TEXT NOT NULL,
                address TEXT NOT NULL,
                country TEXT NOT NULL,
                currency TEXT NOT NULL,
                paymentTermsDays INTEGER NOT NULL,
                notes TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            INSERT INTO clients VALUES (
                'CLI-LEGACY-1', 'Legacy Seafood B.V.', 'Jan', 'jan@legacy.nl', '', '', '', 'Netherlands', 'EUR', 14, 'Preserved', 1700000000000
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE invoices (
                id TEXT NOT NULL PRIMARY KEY,
                clientId TEXT NOT NULL,
                clientName TEXT NOT NULL,
                clientEmail TEXT NOT NULL,
                status TEXT NOT NULL,
                issueDate INTEGER NOT NULL,
                dueDate INTEGER NOT NULL,
                currency TEXT NOT NULL,
                itemsJson TEXT NOT NULL,
                subtotal REAL NOT NULL,
                taxTotal REAL NOT NULL,
                discountTotal REAL NOT NULL,
                totalAmount REAL NOT NULL,
                amountPaid REAL NOT NULL,
                paymentTerms TEXT NOT NULL,
                notes TEXT NOT NULL,
                paidAt INTEGER,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE subscriptions (
                id TEXT NOT NULL PRIMARY KEY,
                clientId TEXT NOT NULL,
                clientName TEXT NOT NULL,
                planName TEXT NOT NULL,
                amount REAL NOT NULL,
                currency TEXT NOT NULL,
                interval TEXT NOT NULL,
                status TEXT NOT NULL,
                nextBillingDate INTEGER NOT NULL,
                notes TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE payments (
                id TEXT NOT NULL PRIMARY KEY,
                invoiceId TEXT NOT NULL,
                clientName TEXT NOT NULL,
                amount REAL NOT NULL,
                currency TEXT NOT NULL,
                paymentMethod TEXT NOT NULL,
                transactionRef TEXT NOT NULL,
                paymentDate INTEGER NOT NULL,
                notes TEXT NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE payouts (
                id TEXT NOT NULL PRIMARY KEY,
                ownerId TEXT NOT NULL,
                ownerName TEXT NOT NULL,
                amount REAL NOT NULL,
                currency TEXT NOT NULL,
                fee REAL NOT NULL,
                netAmount REAL NOT NULL,
                status TEXT NOT NULL,
                destinationBank TEXT NOT NULL,
                destinationIban TEXT NOT NULL,
                destinationBic TEXT NOT NULL,
                payoutSpeed TEXT NOT NULL,
                reference TEXT NOT NULL,
                initiatedAt INTEGER NOT NULL,
                estimatedArrivalAt INTEGER NOT NULL,
                completedAt INTEGER,
                notes TEXT NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            INSERT INTO payouts VALUES (
                'PO-LEGACY-300', 'jurgen-westerveld', 'Jurgen Paul Westerveld', 1200.0, 'EUR', 0.0, 1200.0,
                'COMPLETED', 'ING Bank N.V.', 'NL43 INGB 0006 3721 46', 'INGBNL2A', 'INSTANT',
                'Legacy Draw', 1700000000000, 1700000005000, 1700000005000, 'Preserved payout'
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE orders (
                id TEXT NOT NULL PRIMARY KEY,
                clientID TEXT NOT NULL,
                productIDs TEXT NOT NULL,
                amount REAL NOT NULL,
                status TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                invoiceId TEXT,
                shippingAddress TEXT NOT NULL,
                customerEmail TEXT NOT NULL,
                customerName TEXT NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL("PRAGMA user_version = 3")
        rawDb.close()

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        val preservedClient = roomDb.clientDao().getClientById("CLI-LEGACY-1")
        assertNotNull("Existing v3 client record must survive migration to v5", preservedClient)
        assertEquals("Legacy Seafood B.V.", preservedClient!!.name)

        val preservedPayout = roomDb.payoutDao().getPayoutById("PO-LEGACY-300")
        assertNotNull("Existing v3 payout record must survive migration to v5", preservedPayout)
        assertEquals(1200.0, preservedPayout!!.amount, 0.001)
        assertEquals("STRIPE", preservedPayout.providerRail)

        roomDb.close()
        dbFile.delete()
        }
    }

    @Test
    fun `billing repository encrypts IBAN at rest in Room and decrypts transparently on read`() {
        runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = BillingRepository(db)

        val rawIban = "NL43 INGB 0006 3721 46"
        val payout = PayoutEntity(
            id = "po_enc_test_01",
            ownerId = "alice_uid",
            amount = 450.0,
            currency = "EUR",
            status = PayoutStatus.PROCESSING.name,
            destinationIban = rawIban,
            payoutSpeed = PayoutSpeed.STRIPE_INSTANT.name
        )
        repository.savePayout(payout)

        // Raw DAO read confirms SQLite stores ciphertext, not plaintext IBAN
        val rawStored = db.payoutDao().getPayoutById("po_enc_test_01")
        assertNotNull(rawStored)
        assertTrue(SecureFieldCipher.isEncrypted(rawStored!!.destinationIban))
        assertFalse(rawStored.destinationIban.contains("0006 3721"))

        // Repository read transparently decrypts for authenticated UI display
        val decryptedSingle = repository.getPayoutById("po_enc_test_01")
        assertNotNull(decryptedSingle)
        assertEquals(rawIban, decryptedSingle!!.destinationIban)

        val decryptedList = repository.allPayouts.first()
        assertEquals(1, decryptedList.size)
        assertEquals(rawIban, decryptedList[0].destinationIban)

        db.close()
        }
    }
}
