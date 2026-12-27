package com.oistars.billings

import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.model.BusinessProfile
import com.example.data.model.ExpenseCategory
import com.example.data.model.InvoiceStatus
import com.example.ui.components.FinancialTrendAggregator
import com.example.util.LocalBackupManager
import com.example.util.VatSummaryCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BookkeepingUpgradeTest {

    @Test
    fun vatSummary_deductsCreditNoteAndExpenseInputVat() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.FEBRUARY, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val ts = cal.timeInMillis

        val invoice = InvoiceEntity(
            id = "INV-2026-001",
            clientId = "CLI-1",
            clientName = "Studio Noord",
            status = InvoiceStatus.PAID.name,
            issueDate = ts,
            dueDate = ts,
            subtotal = 1000.0,
            taxTotal = 210.0,
            totalAmount = 1210.0
        )
        val creditNote = InvoiceEntity(
            id = "CN-2026-001",
            clientId = "CLI-1",
            clientName = "Studio Noord",
            status = InvoiceStatus.CREDIT_NOTE.name,
            issueDate = ts,
            dueDate = ts,
            subtotal = 200.0,
            taxTotal = 42.0,
            totalAmount = 242.0
        )
        val expense = ExpenseEntity(
            id = "EXP-1",
            vendorName = "Cloud Host NL",
            category = ExpenseCategory.HOSTING.name,
            description = "Server hosting",
            netAmount = 300.0,
            vatRate = 21.0,
            vatAmount = 63.0,
            grossAmount = 363.0,
            currency = "EUR",
            expenseDate = ts
        )

        val summary = VatSummaryCalculator.computeQuarterSummary(
            invoices = listOf(invoice, creditNote),
            expenses = listOf(expense),
            year = 2026,
            quarter = 1
        )

        assertEquals(1, summary.invoiceCount)
        assertEquals(1, summary.creditNoteCount)
        assertEquals(1, summary.expenseCount)
        assertEquals(800.0, summary.netTaxableTotal, 0.01)
        assertEquals(168.0, summary.vatTotal, 0.01)
        assertEquals(63.0, summary.inputVatTotal, 0.01)
        assertEquals(105.0, summary.netVatDue, 0.01)

        val csv = VatSummaryCalculator.buildVatCsv(summary, BusinessProfile(legalName = "Oistars B.V."))
        assertTrue(csv.contains("INPUT VAT"))
        assertTrue(csv.contains("NET VAT DUE"))
        assertTrue(csv.contains("105.00"))
    }

    @Test
    fun vatSummary_allowsNegativeNetVatReclaimable() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val ts = cal.timeInMillis

        val expense = ExpenseEntity(
            id = "EXP-BIG",
            vendorName = "Laptop Supplier",
            category = ExpenseCategory.OFFICE.name,
            description = "Workstation",
            netAmount = 1000.0,
            vatRate = 21.0,
            vatAmount = 210.0,
            grossAmount = 1210.0,
            currency = "EUR",
            expenseDate = ts
        )

        val summary = VatSummaryCalculator.computeQuarterSummary(
            invoices = emptyList(),
            expenses = listOf(expense),
            year = 2026,
            quarter = 2
        )

        assertEquals(0.0, summary.vatTotal, 0.01)
        assertEquals(210.0, summary.inputVatTotal, 0.01)
        assertEquals(-210.0, summary.netVatDue, 0.01)
    }

    @Test
    fun encryptedBackupEnvelope_roundTripAndWrongPassphraseRejected() {
        val samplePayload = """{"schemaVersion":6,"clients":[{"id":"CLI-1","name":"Test"}]}"""
        val envelope = LocalBackupManager.encryptJsonEnvelope(samplePayload, "strong-pass-123")

        assertTrue(envelope.contains(LocalBackupManager.BACKUP_FORMAT))
        assertTrue(!envelope.contains("CLI-1"))

        val decrypted = LocalBackupManager.decryptJsonEnvelope(envelope, "strong-pass-123")
        assertEquals(samplePayload, decrypted)

        assertThrows(IllegalStateException::class.java) {
            LocalBackupManager.decryptJsonEnvelope(envelope, "wrong-pass-999")
        }
    }

    @Test
    fun statusAndCategoryParsing_supportsNewEnums() {
        assertEquals(InvoiceStatus.CREDIT_NOTE, InvoiceStatus.fromString("CREDIT_NOTE"))
        assertEquals(InvoiceStatus.CREDIT_NOTE, InvoiceStatus.fromString("credit note"))
        assertEquals(ExpenseCategory.HOSTING, ExpenseCategory.fromString("HOSTING"))
        assertEquals(ExpenseCategory.OTHER, ExpenseCategory.fromString("UNKNOWN_CAT"))
    }

    @Test
    fun financialTrends_includesExpensesAndCreditNoteOffset() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val invoice = InvoiceEntity(
            id = "INV-10",
            clientId = "CLI-1",
            clientName = "Client A",
            status = InvoiceStatus.PAID.name,
            issueDate = now,
            dueDate = now,
            subtotal = 500.0,
            taxTotal = 105.0,
            totalAmount = 605.0
        )
        val credit = InvoiceEntity(
            id = "CN-10",
            clientId = "CLI-1",
            clientName = "Client A",
            status = InvoiceStatus.CREDIT_NOTE.name,
            issueDate = now,
            dueDate = now,
            subtotal = 100.0,
            taxTotal = 21.0,
            totalAmount = 121.0
        )
        val expense = ExpenseEntity(
            id = "EXP-10",
            vendorName = "Adobe",
            category = ExpenseCategory.SOFTWARE.name,
            description = "Design suite",
            netAmount = 50.0,
            vatRate = 21.0,
            vatAmount = 10.5,
            grossAmount = 60.5,
            currency = "EUR",
            expenseDate = now
        )

        val points = FinancialTrendAggregator.aggregateMonthlyTrends(
            invoices = listOf(invoice, credit),
            expenses = listOf(expense),
            monthsCount = 3,
            nowMillis = now
        )

        val current = points.last()
        assertEquals(484.0, current.invoicedRevenue, 0.01)
        assertEquals(84.0, current.vatCollected, 0.01)
        assertEquals(60.5, current.expensesOrPayouts, 0.01)
    }
}
