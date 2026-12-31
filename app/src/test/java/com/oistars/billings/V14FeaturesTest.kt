package com.oistars.billings

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.BusinessProfileStore
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.LineItemTemplate
import com.example.data.local.LineItemTemplateStore
import com.example.data.model.BusinessProfile
import com.example.data.model.InvoiceItem
import com.example.data.model.InvoiceItemSerializer
import com.example.data.model.InvoiceStatus
import com.example.data.security.TransactionRiskGuard
import com.example.util.AnnualPnlExporter
import com.example.util.LocalBackupManager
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
import java.io.File
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V14FeaturesTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun epochFor(year: Int, monthZeroBased: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroBased, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun annualPnlSummaryExcludesDraftsAndQuotesSubtractsCreditNotesAndComputesProfit() {
        val year = 2026
        val invoices = listOf(
            // Paid invoice in Jan: net 1000 - 100 discount = 900, tax 189
            InvoiceEntity(
                id = "INV-1",
                clientId = "C1",
                clientName = "Nordic B.V.",
                status = InvoiceStatus.PAID.name,
                issueDate = epochFor(year, Calendar.JANUARY, 10),
                subtotal = 1000.0,
                discountTotal = 100.0,
                taxTotal = 189.0,
                totalAmount = 1089.0,
                amountPaid = 1089.0
            ),
            // Draft invoice (excluded)
            InvoiceEntity(
                id = "INV-DRAFT",
                clientId = "C1",
                clientName = "Nordic B.V.",
                status = InvoiceStatus.DRAFT.name,
                issueDate = epochFor(year, Calendar.FEBRUARY, 5),
                subtotal = 5000.0,
                taxTotal = 1050.0,
                totalAmount = 6050.0
            ),
            // Quote (excluded)
            InvoiceEntity(
                id = "QUO-1",
                clientId = "C1",
                clientName = "Nordic B.V.",
                status = InvoiceStatus.QUOTE.name,
                issueDate = epochFor(year, Calendar.MARCH, 5),
                subtotal = 3000.0,
                taxTotal = 630.0,
                totalAmount = 3630.0
            ),
            // Credit note in Jan: -200 net, -42 VAT
            InvoiceEntity(
                id = "CN-1",
                clientId = "C1",
                clientName = "Nordic B.V.",
                status = InvoiceStatus.CREDIT_NOTE.name,
                issueDate = epochFor(year, Calendar.JANUARY, 20),
                subtotal = -200.0,
                taxTotal = -42.0,
                totalAmount = -242.0
            ),
            // Prior year invoice (excluded)
            InvoiceEntity(
                id = "INV-OLD",
                clientId = "C1",
                clientName = "Nordic B.V.",
                status = InvoiceStatus.PAID.name,
                issueDate = epochFor(2025, Calendar.DECEMBER, 31),
                subtotal = 999.0,
                taxTotal = 209.79,
                totalAmount = 1208.79
            )
        )
        val expenses = listOf(
            ExpenseEntity(
                id = "EXP-1",
                vendorName = "Cloud Host",
                category = "HOSTING",
                expenseDate = epochFor(year, Calendar.JANUARY, 15),
                netAmount = 300.0,
                vatRate = 21.0,
                vatAmount = 63.0,
                grossAmount = 363.0
            )
        )

        val summary = AnnualPnlExporter.computeAnnualSummary(invoices, expenses, year)
        assertEquals(1, summary.invoiceCount)
        assertEquals(1, summary.creditNoteCount)
        assertEquals(1, summary.expenseCount)
        assertEquals(12, summary.monthlyRows.size)
        assertEquals(900.0, summary.grossRevenue, 0.001)
        assertEquals(200.0, summary.creditNotesTotal, 0.001)
        assertEquals(700.0, summary.netRevenue, 0.001)
        assertEquals(300.0, summary.expensesNetTotal, 0.001)
        assertEquals(400.0, summary.netProfit, 0.001)
        assertEquals((400.0 / 700.0) * 100.0, summary.profitMarginPercent, 0.01)
        assertEquals(147.0, summary.outputVatTotal, 0.001)
        assertEquals(63.0, summary.inputVatTotal, 0.001)
        assertEquals(84.0, summary.netVatDue, 0.001)
        assertEquals(400.0, summary.monthlyRows[0].netProfit, 0.001)
    }

    @Test
    fun annualPnlCsvAndPdfExportsWorkAndNeutralizeFormulas() {
        val summary = AnnualPnlExporter.computeAnnualSummary(emptyList(), emptyList(), 2026)
        val profile = BusinessProfile(legalName = "=MALICIOUS()")
        val csv = AnnualPnlExporter.buildCsvContent(summary, profile)
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("'=MALICIOUS()"))
        assertTrue(csv.contains("Gross Revenue (Excl. VAT)"))
        assertTrue(csv.contains("TOTAL"))

        val pdfFile = AnnualPnlExporter.generatePdf(context, summary, BusinessProfile(legalName = "Oistars B.V."))
        try {
            assertTrue(pdfFile.exists())
            assertTrue(pdfFile.length() > 100L)
            assertTrue(pdfFile.readText(Charsets.UTF_8).startsWith("%PDF-1.4"))
        } finally {
            pdfFile.delete()
        }
    }

    @Test
    fun lineItemTemplateStoreRoundTripsAndInvoiceItemAppliesDiscount() {
        context.getSharedPreferences(LineItemTemplateStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        val store = LineItemTemplateStore(context)
        val defaults = store.loadAll()
        assertTrue(defaults.isNotEmpty())

        val custom = LineItemTemplate(
            id = "tpl-audit",
            description = "Security Audit",
            defaultQuantity = 2.0,
            unitPrice = 250.0,
            taxRate = 21.0,
            discountPercent = 10.0
        )
        store.saveTemplate(custom)
        val loaded = store.loadAll()
        assertEquals("Security Audit", loaded.first().description)
        assertEquals(10.0, loaded.first().discountPercent, 0.001)

        store.deleteTemplate("tpl-audit")
        assertFalse(store.loadAll().any { it.id == "tpl-audit" })

        val item = InvoiceItem(
            id = "item-1",
            description = "Security Audit",
            quantity = 2.0,
            unitPrice = 250.0,
            taxRate = 21.0,
            discountPercent = 10.0
        )
        assertEquals(500.0, item.subtotal, 0.001)
        assertEquals(50.0, item.discountAmount, 0.001)
        assertEquals(450.0, item.netAmount, 0.001)
        assertEquals(94.5, item.taxAmount, 0.001)
        assertEquals(544.5, item.totalAmount, 0.001)

        val serialized = InvoiceItemSerializer.toJson(listOf(item))
        val parsed = InvoiceItemSerializer.fromJson(serialized).single()
        assertEquals(10.0, parsed.discountPercent, 0.001)
        assertEquals(544.5, parsed.totalAmount, 0.001)
    }

    @Test
    fun transactionRiskGuardEnforcesStepUpLargeAmountAndVelocityRules() {
        // Step-up strictly over EUR 500.00 (50_000 cents)
        assertFalse(TransactionRiskGuard.requiresStepUp(49_999L))
        assertFalse(TransactionRiskGuard.requiresStepUp(50_000L))
        assertTrue(TransactionRiskGuard.requiresStepUp(50_001L))
        assertFalse(TransactionRiskGuard.requiresStepUp(500.00))
        assertTrue(TransactionRiskGuard.requiresStepUp(500.01))

        val now = 1_700_000_000_000L
        // Large amount strictly over EUR 5,000.00 (500_000 cents)
        assertTrue(TransactionRiskGuard.evaluateFlags(500_000L, emptyList(), now).isEmpty())
        val largeFlags = TransactionRiskGuard.evaluateFlags(500_001L, emptyList(), now)
        assertTrue(largeFlags.any { it.rule.ruleKey == "large_amount" })

        // Velocity triggers on 6th transfer inside 10-minute rolling window
        val fourRecent = (1..4).map { now - it * 10_000L }
        assertTrue(TransactionRiskGuard.evaluateFlags(100L, fourRecent, now).isEmpty())
        val fiveRecent = (1..5).map { now - it * 10_000L }
        val velocityFlags = TransactionRiskGuard.evaluateFlags(100L, fiveRecent, now)
        assertTrue(velocityFlags.any { it.rule.ruleKey == "velocity" })

        // Expired timestamps outside window do not trigger velocity
        val expiredPlusFour = listOf(now - 11 * 60 * 1000L) + fourRecent
        assertTrue(TransactionRiskGuard.evaluateFlags(100L, expiredPlusFour, now).isEmpty())
    }

    @Test
    fun localBackupV10RoundTripsExpenseReceiptPath() = runBlocking {
        val profileStore = BusinessProfileStore(context)
        val expense = ExpenseEntity(
            id = "EXP-RCP-1",
            vendorName = "KPN",
            category = "TELECOM",
            netAmount = 50.0,
            vatRate = 21.0,
            vatAmount = 10.5,
            grossAmount = 60.5,
            receiptImagePath = "/data/user/0/com.oistars.billings/files/expense_receipts/receipt_1.jpg"
        )
        database.expenseDao().insertExpense(expense)

        val tempFile = File.createTempFile("oistars_v10_backup", ".json", context.cacheDir)
        val uri = Uri.fromFile(tempFile)
        val freshDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val exportRes = LocalBackupManager.exportEncryptedBackup(context, database, profileStore, uri, "PassV10!")
            assertTrue(exportRes.isSuccess)
            val restoreRes = LocalBackupManager.restoreEncryptedBackup(context, freshDb, profileStore, uri, "PassV10!")
            assertTrue(restoreRes.isSuccess)

            val restored = freshDb.expenseDao().getAllExpensesOnce().single()
            assertEquals(expense.receiptImagePath, restored.receiptImagePath)
        } finally {
            freshDb.close()
            tempFile.delete()
        }
    }

    @Test
    fun migration9To10AddsReceiptImagePathWithoutDataLoss() = runBlocking {
        val dbFile = File(context.cacheDir, "migration_v9_test.db")
        if (dbFile.exists()) dbFile.delete()

        val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        // Minimal schema matching v9 tables via SupportSQLite fallback: create real v9 expenses table
        rawDb.execSQL(
            """
            CREATE TABLE clients (
                id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, contactPerson TEXT NOT NULL,
                email TEXT NOT NULL, phone TEXT NOT NULL, taxNumber TEXT NOT NULL, address TEXT NOT NULL,
                country TEXT NOT NULL, currency TEXT NOT NULL, paymentTermsDays INTEGER NOT NULL,
                notes TEXT NOT NULL, createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE invoices (
                id TEXT NOT NULL PRIMARY KEY, clientId TEXT NOT NULL, clientName TEXT NOT NULL,
                clientEmail TEXT NOT NULL, status TEXT NOT NULL, issueDate INTEGER NOT NULL,
                dueDate INTEGER NOT NULL, currency TEXT NOT NULL, itemsJson TEXT NOT NULL,
                subtotal REAL NOT NULL, taxTotal REAL NOT NULL, discountTotal REAL NOT NULL,
                totalAmount REAL NOT NULL, amountPaid REAL NOT NULL, paymentTerms TEXT NOT NULL,
                notes TEXT NOT NULL, paidAt INTEGER, createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE subscriptions (
                id TEXT NOT NULL PRIMARY KEY, clientId TEXT NOT NULL, clientName TEXT NOT NULL,
                planName TEXT NOT NULL, amount REAL NOT NULL, currency TEXT NOT NULL,
                interval TEXT NOT NULL, status TEXT NOT NULL, nextBillingDate INTEGER NOT NULL,
                notes TEXT NOT NULL, createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE payments (
                id TEXT NOT NULL PRIMARY KEY, invoiceId TEXT NOT NULL, clientName TEXT NOT NULL,
                amount REAL NOT NULL, currency TEXT NOT NULL, paymentMethod TEXT NOT NULL,
                transactionRef TEXT NOT NULL, paymentDate INTEGER NOT NULL, notes TEXT NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE payouts (
                id TEXT NOT NULL PRIMARY KEY, ownerId TEXT NOT NULL, ownerName TEXT NOT NULL,
                amount REAL NOT NULL, currency TEXT NOT NULL, fee REAL NOT NULL, netAmount REAL NOT NULL,
                status TEXT NOT NULL, destinationBank TEXT NOT NULL, destinationIban TEXT NOT NULL,
                destinationBic TEXT NOT NULL, payoutSpeed TEXT NOT NULL, reference TEXT NOT NULL,
                initiatedAt INTEGER NOT NULL, estimatedArrivalAt INTEGER NOT NULL, completedAt INTEGER,
                notes TEXT NOT NULL, stripePayoutId TEXT, stripeBalanceTxId TEXT,
                stripeArrivalDate INTEGER, stripeDestinationBankId TEXT, ingTransactionId TEXT,
                providerRail TEXT NOT NULL DEFAULT 'STRIPE'
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE orders (
                id TEXT NOT NULL PRIMARY KEY, clientID TEXT NOT NULL, productIDs TEXT NOT NULL,
                amount REAL NOT NULL, status TEXT NOT NULL, timestamp INTEGER NOT NULL,
                invoiceId TEXT, shippingAddress TEXT NOT NULL, customerEmail TEXT NOT NULL,
                customerName TEXT NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE expenses (
                id TEXT NOT NULL PRIMARY KEY, vendorName TEXT NOT NULL, category TEXT NOT NULL,
                description TEXT NOT NULL, expenseDate INTEGER NOT NULL, netAmount REAL NOT NULL,
                vatRate REAL NOT NULL, vatAmount REAL NOT NULL, grossAmount REAL NOT NULL,
                currency TEXT NOT NULL, receiptRef TEXT NOT NULL, notes TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            INSERT INTO expenses VALUES (
                'EXP-V9', 'Legacy Vendor', 'SOFTWARE', 'Annual SaaS', 1700000000000,
                100.0, 21.0, 21.0, 121.0, 'EUR', 'REF-9', '', 1700000000000
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE trading_wallets (
                id TEXT NOT NULL PRIMARY KEY, mode TEXT NOT NULL, currency TEXT NOT NULL,
                availableBalance REAL NOT NULL, lockedBalance REAL NOT NULL, updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE bot_configs (
                id TEXT NOT NULL PRIMARY KEY, enabled INTEGER NOT NULL, killSwitch INTEGER NOT NULL,
                symbol TEXT NOT NULL, maxOrderAmount REAL NOT NULL, maxDailyLoss REAL NOT NULL,
                minConfidence REAL NOT NULL, activeMode TEXT NOT NULL, targetCurrency TEXT NOT NULL,
                kycStatus TEXT NOT NULL, signalAlertsEnabled INTEGER NOT NULL,
                kycLegalName TEXT NOT NULL, kycCountryCode TEXT NOT NULL, kycDocType TEXT NOT NULL,
                kycRefId TEXT NOT NULL, kycSubmittedAt INTEGER NOT NULL,
                strategyPreset TEXT NOT NULL, stopLossPercent REAL NOT NULL,
                takeProfitPercent REAL NOT NULL, updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE bot_orders (
                id TEXT NOT NULL PRIMARY KEY, mode TEXT NOT NULL, symbol TEXT NOT NULL,
                side TEXT NOT NULL, qty REAL NOT NULL, price REAL NOT NULL, notionalAmount REAL NOT NULL,
                status TEXT NOT NULL, signalConfidence REAL NOT NULL, brokerOrderId TEXT NOT NULL,
                realizedPnl REAL NOT NULL, createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        rawDb.execSQL(
            """
            CREATE TABLE bot_positions (
                id TEXT NOT NULL PRIMARY KEY, mode TEXT NOT NULL, symbol TEXT NOT NULL,
                side TEXT NOT NULL, qty REAL NOT NULL, entryPrice REAL NOT NULL,
                notionalAmount REAL NOT NULL, quoteCurrency TEXT NOT NULL, status TEXT NOT NULL,
                exitPrice REAL, realizedPnl REAL NOT NULL, openedAt INTEGER NOT NULL,
                closedAt INTEGER, stopLossPrice REAL, takeProfitPrice REAL
            )
            """.trimIndent()
        )
        rawDb.execSQL("PRAGMA user_version = 9")
        rawDb.close()

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            val preserved = roomDb.expenseDao().getAllExpensesOnce().single()
            assertEquals("EXP-V9", preserved.id)
            assertEquals("Legacy Vendor", preserved.vendorName)
            assertNotNull(preserved.receiptImagePath)
            assertEquals("", preserved.receiptImagePath)
        } finally {
            roomDb.close()
            dbFile.delete()
        }
    }
}
