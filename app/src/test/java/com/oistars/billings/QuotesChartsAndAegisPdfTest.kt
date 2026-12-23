package com.oistars.billings

import android.content.Context
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.BusinessProfileStore
import com.example.data.local.InvoiceEntity
import com.example.data.local.PayoutEntity
import com.example.data.local.PayoutStatus
import com.example.data.model.InvoiceStatus
import com.example.data.model.Order
import com.example.data.security.AegisDidProfile
import com.example.data.security.AegisIdentityState
import com.example.data.security.AegisMerkleBlock
import com.example.data.security.AegisVerificationReport
import com.example.ui.components.AegisIdentityPanel
import com.example.ui.components.FinancialTrendAggregator
import com.example.ui.theme.MyApplicationTheme
import com.example.util.AegisAuditPdfExporter
import com.example.util.VatSummaryCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuotesChartsAndAegisPdfTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun quoteStatusExcludedFromVatSummary() {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val year = cal.get(Calendar.YEAR)
        val quarter = (cal.get(Calendar.MONTH) / 3) + 1

        val finalized = InvoiceEntity(
            id = "INV-10001",
            clientId = "CLI-1",
            clientName = "Nordic Store",
            status = InvoiceStatus.PAID.name,
            issueDate = now,
            dueDate = now,
            subtotal = 100.0,
            taxTotal = 21.0,
            totalAmount = 121.0
        )
        val quote = InvoiceEntity(
            id = "QTE-20001",
            clientId = "CLI-1",
            clientName = "Nordic Store",
            status = InvoiceStatus.QUOTE.name,
            issueDate = now,
            dueDate = now,
            subtotal = 500.0,
            taxTotal = 105.0,
            totalAmount = 605.0
        )

        val summary = VatSummaryCalculator.computeQuarterSummary(listOf(finalized, quote), year, quarter)
        assertEquals(InvoiceStatus.QUOTE, quote.invoiceStatus)
        assertEquals(1, summary.invoiceCount)
        assertEquals(21.0, summary.vatTotal, 0.001)
        assertEquals(100.0, summary.netTaxableTotal, 0.001)
    }

    @Test
    fun financialTrendAggregatorComputesRevenuePayoutsAndVatExcludingQuotes() {
        val now = System.currentTimeMillis()
        val invoices = listOf(
            InvoiceEntity(
                id = "INV-1",
                clientId = "C1",
                clientName = "Alpha",
                status = InvoiceStatus.PAID.name,
                issueDate = now,
                subtotal = 200.0,
                taxTotal = 42.0,
                totalAmount = 242.0
            ),
            InvoiceEntity(
                id = "QTE-1",
                clientId = "C1",
                clientName = "Alpha",
                status = InvoiceStatus.QUOTE.name,
                issueDate = now,
                subtotal = 900.0,
                taxTotal = 189.0,
                totalAmount = 1089.0
            )
        )
        val orders = listOf(
            Order(id = "ORD-1", clientID = "C1", amount = 58.0, status = "PAID", timestamp = now)
        )
        val payouts = listOf(
            PayoutEntity(
                id = "PO-1",
                amount = 100.0,
                status = PayoutStatus.COMPLETED.name,
                initiatedAt = now
            ),
            PayoutEntity(
                id = "PO-2",
                amount = 40.0,
                status = PayoutStatus.CANCELLED.name,
                initiatedAt = now
            )
        )

        val points = FinancialTrendAggregator.aggregateMonthlyTrends(
            invoices = invoices,
            orders = orders,
            payouts = payouts,
            monthsCount = 6,
            nowMillis = now
        )
        assertEquals(6, points.size)
        val currentMonth = points.last()
        assertEquals(300.0, currentMonth.invoicedRevenue, 0.001) // 242 invoice + 58 order
        assertEquals(100.0, currentMonth.expensesOrPayouts, 0.001) // excludes cancelled
        assertEquals(42.0, currentMonth.vatCollected, 0.001) // excludes quote
        assertEquals(200.0, currentMonth.netFlow, 0.001)
    }

    @Test
    fun aegisAuditPdfExporterGeneratesValidPdfWithDidAndMerkleRoot() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state = AegisIdentityState(
            profile = AegisDidProfile(
                did = "did:aegis:0123456789abcdef0123456789abcdef",
                alias = "Jurgen",
                publicKeyHex = "abcd1234",
                isHardwareKeystore = false
            ),
            auditChain = listOf(
                AegisMerkleBlock(
                    blockHeight = 0,
                    hash = "aaaa1111bbbb2222cccc3333dddd4444",
                    previousHash = "0000000000000000",
                    merkleRoot = "merkle_root_test_hash_12345",
                    action = "IDENTITY_ENROLLED",
                    subjectDid = "did:aegis:0123456789abcdef0123456789abcdef",
                    summary = "Provisioned device identity",
                    signatureHex = "sig1234567890",
                    timestamp = System.currentTimeMillis()
                )
            ),
            verificationReport = AegisVerificationReport(
                isValid = true,
                blocksChecked = 1,
                computedMerkleRoot = "merkle_root_test_hash_12345",
                signaturesChecked = 1,
                allSignaturesValid = true
            )
        )

        val pdfFile = AegisAuditPdfExporter.generateAuditPdf(context, state, "Jurgen")
        assertTrue(pdfFile.exists())
        val content = pdfFile.readText()
        assertTrue(content.startsWith("%PDF-1.4"))
        assertTrue(content.contains("did:aegis:0123456789abcdef0123456789abcdef"))
        assertTrue(content.contains("merkle_root_test_hash_12345"))
        assertTrue(content.contains("IDENTITY_ENROLLED"))
    }

    @Test
    fun businessProfileStorePersistsAppLanguage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = BusinessProfileStore(context)
        store.setAppLanguage("nl")
        assertEquals("nl", store.load().appLanguage)
        store.setAppLanguage("en")
        assertEquals("en", store.load().appLanguage)
        store.setAppLanguage("system")
        assertEquals("system", store.load().appLanguage)
    }

    @Test
    fun aegisIdentityPanelDisplaysExportPdfButton() {
        var clicked = false
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                AegisIdentityPanel(
                    state = AegisIdentityState(
                        profile = AegisDidProfile(
                            did = "did:aegis:test1234",
                            alias = "Owner",
                            publicKeyHex = "deadbeef",
                            isHardwareKeystore = false
                        )
                    ),
                    onVerifyChallenge = {},
                    onRotateIdentity = {},
                    onToggleChallengeStepUp = {},
                    onGenerateProof = { _, _ -> },
                    onVerifyMerkleChain = {},
                    onExportAuditPdf = { clicked = true },
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            }
        }
        composeRule.onNodeWithTag("aegis_export_pdf_btn")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(clicked)
    }
}
