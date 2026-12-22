package com.oistars.billings

import android.content.Context
import android.content.res.Configuration
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.InvoiceEntity
import com.example.data.model.BusinessProfile
import com.example.data.model.InvoiceItem
import com.example.data.model.InvoiceItemSerializer
import com.example.data.model.InvoiceStatus
import com.example.data.security.AegisIdentityManager
import com.example.util.InvoicePdfExporter
import com.example.util.OverdueReminderNotifier
import com.example.util.SepaQrCodeGenerator
import com.example.util.VatSummaryCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SepaQrVatAndReminderTest {

    private lateinit var context: Context
    private val profile = BusinessProfile(
        legalName = "Oistars Webshop Brands B.V.",
        billingOwnerName = "Jurgen Paul Westerveld",
        ibanNumber = "NL43INGB0006372146",
        bicCode = "INGBNL2A",
        vatNumber = "NL860000000B01",
        kvkNumber = "74000000",
        currency = "EUR"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    private fun dateMs(year: Int, monthZeroIndexed: Int, day: Int): Long =
        Calendar.getInstance().apply {
            clear()
            set(year, monthZeroIndexed, day, 12, 0, 0)
        }.timeInMillis

    private fun sampleInvoice(
        id: String = "INV-2026-500",
        currency: String = "EUR",
        status: InvoiceStatus = InvoiceStatus.PENDING,
        issueMs: Long = dateMs(2026, Calendar.FEBRUARY, 10),
        dueMs: Long = dateMs(2026, Calendar.FEBRUARY, 24),
        amountPaid: Double = 0.0,
        items: List<InvoiceItem> = listOf(
            InvoiceItem(description = "Service", quantity = 1.0, unitPrice = 100.0, taxRate = 21.0)
        )
    ): InvoiceEntity {
        val sub = items.sumOf { it.subtotal }
        val tax = items.sumOf { it.taxAmount }
        val total = sub + tax
        return InvoiceEntity(
            id = id,
            clientId = "CLI-1",
            clientName = "Test Client B.V.",
            clientEmail = "client@example.com",
            status = status.name,
            issueDate = issueMs,
            dueDate = dueMs,
            currency = currency,
            itemsJson = InvoiceItemSerializer.toJson(items),
            subtotal = sub,
            taxTotal = tax,
            discountTotal = 0.0,
            totalAmount = total,
            amountPaid = amountPaid,
            paymentTerms = "Net 14",
            notes = "",
            paidAt = if (status == InvoiceStatus.PAID) issueMs else null,
            createdAt = issueMs
        )
    }

    @Test
    fun sepaQr_validUnpaidEurInvoice_buildsEpc06912PayloadAndMatrix() {
        val inv = sampleInvoice()
        val payload = SepaQrCodeGenerator.buildEpcPayload(inv, profile)
        assertNotNull(payload)
        val lines = payload!!.split("\n")
        assertEquals("BCD", lines[0])
        assertEquals("002", lines[1])
        assertEquals("1", lines[2])
        assertEquals("SCT", lines[3])
        assertEquals("INGBNL2A", lines[4])
        assertEquals("Jurgen Paul Westerveld", lines[5])
        assertEquals("NL43INGB0006372146", lines[6])
        assertEquals("EUR121.00", lines[7])
        assertEquals("Invoice INV-2026-500", lines[10])

        val matrix = SepaQrCodeGenerator.encodeQrMatrix(payload, marginModules = 1)
        assertEquals(matrix.width, matrix.height)
        assertTrue(matrix.width >= 21)
        var darkCount = 0
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) darkCount++
            }
        }
        assertTrue(darkCount > 0)
    }

    @Test
    fun sepaQr_nonEurOrPaidOrInvalidIban_returnsNull() {
        assertNull(SepaQrCodeGenerator.buildEpcPayload(sampleInvoice(currency = "USD"), profile))
        assertNull(SepaQrCodeGenerator.buildEpcPayload(sampleInvoice(amountPaid = 121.0), profile))
        assertNull(SepaQrCodeGenerator.buildEpcPayload(sampleInvoice(), profile.copy(ibanNumber = "BAD")))
    }

    @Test
    fun pdfExport_unpaidEurInvoice_includesSepaEpcQrPayload() {
        val inv = sampleInvoice(id = "INV-QR-1")
        val file = InvoicePdfExporter.generateInvoicePdf(context, inv, profile)
        assertTrue(file.exists() && file.length() > 0)
        val text = file.readText()
        assertTrue(text.contains("SEPA_EPC_QR: BCD|002|1|SCT|INGBNL2A|Jurgen Paul Westerveld|NL43INGB0006372146|EUR121.00"))
    }

    @Test
    fun vatSummary_excludesDraftAndBucketsRatesCorrectly() {
        val q1Paid = sampleInvoice(
            id = "INV-Q1-1",
            status = InvoiceStatus.PAID,
            issueMs = dateMs(2026, Calendar.JANUARY, 15),
            amountPaid = 230.0,
            items = listOf(
                InvoiceItem(description = "Dev", quantity = 1.0, unitPrice = 100.0, taxRate = 21.0),
                InvoiceItem(description = "Books", quantity = 1.0, unitPrice = 100.0, taxRate = 9.0)
            )
        )
        val q1Zero = sampleInvoice(
            id = "INV-Q1-2",
            status = InvoiceStatus.PENDING,
            issueMs = dateMs(2026, Calendar.MARCH, 20),
            items = listOf(InvoiceItem(description = "EU Reverse", quantity = 1.0, unitPrice = 50.0, taxRate = 0.0))
        )
        val q1Draft = sampleInvoice(
            id = "INV-Q1-DRAFT",
            status = InvoiceStatus.DRAFT,
            issueMs = dateMs(2026, Calendar.FEBRUARY, 1)
        )
        val q2Invoice = sampleInvoice(
            id = "INV-Q2-1",
            status = InvoiceStatus.PAID,
            issueMs = dateMs(2026, Calendar.APRIL, 5),
            amountPaid = 121.0
        )

        val summary = VatSummaryCalculator.computeQuarterSummary(
            invoices = listOf(q1Paid, q1Zero, q1Draft, q2Invoice),
            year = 2026,
            quarter = 1
        )
        assertEquals(2, summary.invoiceCount)
        assertEquals(1, summary.paidCount)
        assertEquals(250.0, summary.netTaxableTotal, 0.001)
        assertEquals(30.0, summary.vatTotal, 0.001)
        assertEquals(280.0, summary.grossTotal, 0.001)
        assertEquals(3, summary.rateBreakdowns.size)
        assertEquals(21.0, summary.rateBreakdowns[0].ratePercent, 0.001)
        assertEquals(9.0, summary.rateBreakdowns[1].ratePercent, 0.001)
        assertEquals(0.0, summary.rateBreakdowns[2].ratePercent, 0.001)

        val csv = VatSummaryCalculator.buildVatCsv(summary, profile.copy(legalName = "=HYPERLINK(\"evil\")"))
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("Q1 2026 TOTAL"))
        assertTrue(csv.contains("'=HYPERLINK"))
    }

    @Test
    fun overdueReminderNotifier_noOverdue_returnsFalseWithoutCrash() {
        OverdueReminderNotifier.ensureChannel(context)
        val paidInv = sampleInvoice(status = InvoiceStatus.PAID, amountPaid = 121.0)
        assertFalse(OverdueReminderNotifier.notifyOverdueIfNeeded(context, listOf(paidInv), forceNotify = true))
    }

    @Test
    fun freshAppDatabase_containsZeroDemoSeedRecords() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals(0, db.clientDao().getAllClients().first().size)
            assertEquals(0, db.invoiceDao().getAllInvoices().first().size)
            assertEquals(0, db.payoutDao().getAllPayouts().first().size)
            assertEquals(0, db.orderDao().getAllOrders().first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun aegisSyncWithFirestore_fallsBackToLocalChainGracefully() = runBlocking {
        val manager = AegisIdentityManager(context, firestoreOverride = null)
        manager.ensureIdentityProvisioned("user_sync_test", "Jurgen")
        val result = manager.syncChainWithFirestore("user_sync_test")
        assertTrue(result.isSuccess)
        assertTrue((result.getOrNull() ?: 0) >= 1)
    }

    @Test
    fun dutchLocalization_resolvesNlStrings() {
        val nlConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("nl"))
        }
        val nlContext = context.createConfigurationContext(nlConfig)
        assertEquals("Facturen", nlContext.getString(R.string.nav_invoices))
        assertEquals("Uitbetalingen", nlContext.getString(R.string.nav_payouts))
        assertEquals("BTW", nlContext.getString(R.string.action_vat_short))
        assertEquals("BTW-overzicht per kwartaal", nlContext.getString(R.string.vat_summary_title))
    }
}
