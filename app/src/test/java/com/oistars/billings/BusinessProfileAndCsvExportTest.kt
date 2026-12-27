package com.oistars.billings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BusinessProfileStore
import com.example.data.local.InvoiceEntity
import com.example.data.local.SecureFieldCipher
import com.example.data.model.BusinessProfile
import com.example.util.InvoiceCsvExporter
import com.example.util.InvoicePdfExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BusinessProfileAndCsvExportTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(BusinessProfileStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `business profile validates IBAN and BIC formats and formats display strings`() {
        assertTrue(BusinessProfile.isValidIbanFormat("NL43 INGB 0006 3721 46"))
        assertTrue(BusinessProfile.isValidIbanFormat("nl43ingb0006372146"))
        assertTrue(BusinessProfile.isValidIbanFormat("NL91 ABNA 0417 1643 00"))
        assertTrue(BusinessProfile.isValidIbanFormat("DE89 3704 0044 0532 0130 00"))
        assertTrue(BusinessProfile.isValidIbanFormat("GB82 WEST 1234 5698 7654 32"))
        // Single-digit typos and mismatched bank codes must fail ISO 13616 MOD-97-10 checksum verification
        assertFalse(BusinessProfile.isValidIbanFormat("NL91 RABO 0417 1643 00"))
        assertFalse(BusinessProfile.isValidIbanFormat("NL44 INGB 0006 3721 46"))
        assertFalse(BusinessProfile.isValidIbanFormat("NL43 INGB 0006 3721 47"))
        assertFalse(BusinessProfile.isValidIbanFormat("DE89 3704 0044 0532 0130 01"))
        assertFalse(BusinessProfile.isValidIbanFormat("INVALID"))
        assertFalse(BusinessProfile.isValidIbanFormat("1234567890"))

        assertEquals("", com.example.data.service.IngBankHelpers.normalizeIban(null))
        assertEquals("••••", com.example.data.service.IngBankHelpers.maskIban(""))

        assertTrue(BusinessProfile.isValidBicFormat("INGBNL2A"))
        assertTrue(BusinessProfile.isValidBicFormat("INGBNL2AXXX"))
        assertFalse(BusinessProfile.isValidBicFormat("12345"))
        assertFalse(BusinessProfile.isValidBicFormat("INGB"))

        assertEquals("NL43 INGB 0006 3721 46", BusinessProfile.formatIbanDisplay("nl43ingb0006372146"))
        assertEquals("USD", BusinessProfile.parseCurrencyCode("USD ($)"))
        assertEquals("GBP", BusinessProfile.parseCurrencyCode("GBP (£)"))
        assertEquals("EUR", BusinessProfile.parseCurrencyCode("EUR (€)"))
    }

    @Test
    fun `business profile store persists edits and encrypts IBAN at rest`() {
        val store = BusinessProfileStore(context)
        val custom = BusinessProfile(
            billingOwnerName = "Elena van Dijk",
            billingOwnerEmail = "elena@acme.nl",
            legalName = "Acme Europe B.V.",
            vatNumber = "nl123456789b01",
            kvkNumber = "99887766",
            businessAddress = "Herengracht 100, Amsterdam",
            currency = "USD ($)",
            defaultTermsDays = 30,
            bankName = "Rabobank",
            ibanNumber = "nl91rabo0417164300",
            bicCode = "rabonl2u",
            defaultVatRate = 9.0,
            autoEmailReceipts = false,
            biometricLock = true,
            isDarkTheme = true
        )

        val saved = store.save(custom)
        assertEquals("NL123456789B01", saved.vatNumber)
        assertEquals("USD", saved.currency)
        assertEquals("NL91 RABO 0417 1643 00", saved.ibanNumber)
        assertEquals("RABONL2U", saved.bicCode)

        val rawStored = context.getSharedPreferences(BusinessProfileStore.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(BusinessProfileStore.KEY_IBAN_ENCRYPTED, null)
        assertNotNull(rawStored)
        assertTrue("Stored IBAN must be encrypted with enc:v1: prefix", SecureFieldCipher.isEncrypted(rawStored))
        assertFalse("Stored IBAN must not contain plaintext IBAN", rawStored!!.contains("RABO0417164300"))

        val reloaded = store.load()
        assertEquals("Elena van Dijk", reloaded.billingOwnerName)
        assertEquals("elena@acme.nl", reloaded.billingOwnerEmail)
        assertEquals("Acme Europe B.V.", reloaded.legalName)
        assertEquals("NL123456789B01", reloaded.vatNumber)
        assertEquals("99887766", reloaded.kvkNumber)
        assertEquals("Herengracht 100, Amsterdam", reloaded.businessAddress)
        assertEquals("USD", reloaded.currency)
        assertEquals(30, reloaded.defaultTermsDays)
        assertEquals("Rabobank", reloaded.bankName)
        assertEquals("NL91 RABO 0417 1643 00", reloaded.ibanNumber)
        assertEquals("RABONL2U", reloaded.bicCode)
        assertEquals(9.0, reloaded.defaultVatRate, 0.001)
        assertFalse(reloaded.autoEmailReceipts)
        assertTrue(reloaded.biometricLock)
        assertTrue(reloaded.isDarkTheme)

        store.setDarkTheme(false)
        store.setBiometricLock(false)
        store.setAutoEmailReceipts(true)
        val afterToggles = store.load()
        assertFalse(afterToggles.isDarkTheme)
        assertFalse(afterToggles.biometricLock)
        assertTrue(afterToggles.autoEmailReceipts)
    }

    @Test
    fun `csv exporter includes BOM, RFC-4180 escaping, formula neutralization, and custom profile`() {
        val profile = BusinessProfile(
            billingOwnerName = "Elena van Dijk",
            legalName = "Acme, Europe \"B.V.\"",
            vatNumber = "NL123456789B01",
            kvkNumber = "99887766",
            bankName = "Rabobank",
            ibanNumber = "NL91 RABO 0417 1643 00",
            bicCode = "RABONL2U"
        )
        val invoice = InvoiceEntity(
            id = "INV-CSV-01",
            clientId = "C1",
            clientName = "=SUM(A1:A2)",
            clientEmail = "+alert@evil.com",
            subtotal = 100.0,
            taxTotal = 21.0,
            discountTotal = 0.0,
            totalAmount = 121.0,
            amountPaid = 0.0,
            currency = "EUR",
            paymentTerms = "-Net 14",
            notes = "@cmd\nline2",
            issueDate = 1772841600000L,
            dueDate = 1774051200000L
        )

        val csv = InvoiceCsvExporter.buildCsvContent(listOf(invoice), profile)
        assertTrue("CSV must start with UTF-8 BOM", csv.startsWith("\uFEFF"))
        assertTrue("Header should include IBAN column", csv.contains(",IBAN,BIC"))
        assertTrue("Leading '=' must be neutralized", csv.contains("'=SUM(A1:A2)"))
        assertTrue("Leading '+' must be neutralized", csv.contains("'+alert@evil.com"))
        assertTrue("Leading '-' must be neutralized", csv.contains("'-Net 14"))
        assertTrue("Leading '@' and newline must be neutralized and quoted", csv.contains("\"'@cmd\nline2\""))
        assertTrue("Commas and quotes in legal name must be RFC-4180 escaped", csv.contains("\"Acme, Europe \"\"B.V.\"\"\""))
        assertTrue("Custom IBAN and BIC must be exported", csv.contains("NL91RABO0417164300,RABONL2U"))

        val file = InvoiceCsvExporter.generateCsvFile(context, listOf(invoice), "Test Export/01", profile)
        assertTrue(file.exists())
        assertTrue(file.name.endsWith(".csv"))
        assertFalse(file.name.contains("/"))
    }

    @Test
    fun `pdf exporter embeds custom business profile details in generated output`() {
        val customProfile = BusinessProfile(
            billingOwnerName = "Elena van Dijk",
            legalName = "Acme Europe B.V.",
            vatNumber = "NL123456789B01",
            kvkNumber = "99887766",
            bankName = "Rabobank",
            ibanNumber = "NL91 RABO 0417 1643 00",
            bicCode = "RABONL2U"
        )
        val invoice = InvoiceEntity(
            id = "INV-PDF-01",
            clientId = "C1",
            clientName = "Client Alpha",
            clientEmail = "alpha@example.com",
            totalAmount = 500.0,
            amountPaid = 0.0,
            currency = "EUR",
            issueDate = 1772841600000L,
            dueDate = 1774051200000L
        )

        val pdfFile = InvoicePdfExporter.generateInvoicePdf(context, invoice, customProfile)
        assertTrue(pdfFile.exists())
        val content = pdfFile.readText(Charsets.UTF_8)
        assertTrue(content.contains("Acme Europe B.V."))
        assertTrue(content.contains("NL123456789B01"))
        assertTrue(content.contains("99887766"))
        assertTrue(content.contains("Elena van Dijk"))
        assertTrue(content.contains("Rabobank"))
        assertTrue(content.contains("NL91RABO0417164300"))
        assertTrue(content.contains("RABONL2U"))
    }
}
