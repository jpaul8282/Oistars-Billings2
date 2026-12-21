package com.oistars.billings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.local.InvoiceEntity
import com.example.data.model.Order
import com.example.ui.components.RevenueChart
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.FinancialMetrics
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RevenueChartUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun monthMillis(offsetMonths: Int): Long =
        Calendar.getInstance().apply {
            add(Calendar.MONTH, offsetMonths)
        }.timeInMillis

    @Test
    fun `revenue chart displays live badge and switches timeframe and series`() {
        val orders = listOf(
            Order(id = "O-1", clientID = "C1", amount = 1000.0, status = "PAID", timestamp = monthMillis(-2)),
            Order(id = "O-2", clientID = "C1", amount = 1500.0, status = "PAID", timestamp = monthMillis(-1)),
            Order(id = "O-3", clientID = "C1", amount = 2500.0, status = "PAID", timestamp = monthMillis(0))
        )
        val invoices = listOf(
            InvoiceEntity(
                id = "INV-1",
                clientId = "C1",
                clientName = "Acme B.V.",
                clientEmail = "ap@acme.nl",
                totalAmount = 2000.0,
                amountPaid = 2000.0,
                issueDate = monthMillis(0),
                dueDate = monthMillis(0)
            )
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                RevenueChart(orders = orders, invoices = invoices)
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("revenue_chart_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("revenue_chart_canvas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("revenue_chart_realtime_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("LIVE").assertIsDisplayed()

        composeTestRule.onNodeWithTag("revenue_timeframe_3M").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("revenue_series_orders").performClick()
        composeTestRule.waitForIdle()
        // 1000 + 1500 + 2500 = 5000
        composeTestRule.onNodeWithTag("revenue_chart_period_total").assertTextContains("5", substring = true)

        composeTestRule.onNodeWithTag("revenue_series_billed").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("revenue_chart_tooltip").assertIsDisplayed()
    }

    @Test
    fun `revenue chart displays negative trend percentage without clamping to zero`() {
        val orders = listOf(
            Order(id = "O-HIGH", clientID = "C1", amount = 5000.0, status = "PAID", timestamp = monthMillis(-2)),
            Order(id = "O-MID", clientID = "C1", amount = 3000.0, status = "PAID", timestamp = monthMillis(-1)),
            Order(id = "O-LOW", clientID = "C1", amount = 1000.0, status = "PAID", timestamp = monthMillis(0))
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                RevenueChart(orders = orders, invoices = emptyList())
            }
        }

        composeTestRule.onNodeWithTag("revenue_timeframe_3M").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("revenue_series_orders").performClick()
        composeTestRule.waitForIdle()
        // (1000 - 5000) / 5000 = -80.0%
        composeTestRule.onNodeWithText("-80.0%").assertIsDisplayed()
    }

    @Test
    fun `revenue chart shows NO DATA badge and empty state when no orders or invoices exist`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                RevenueChart(orders = emptyList(), invoices = emptyList())
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("NO DATA").assertIsDisplayed()
        composeTestRule.onNodeWithTag("revenue_chart_empty_state").assertIsDisplayed()
    }

    @Test
    fun `dashboard displays IBAN payout destination for Jurgen and monthly revenue chart`() {
        composeTestRule.setContent {
            MyApplicationTheme {
                DashboardScreen(
                    metrics = FinancialMetrics(
                        totalInvoiced = 8500.0,
                        totalPaid = 6500.0,
                        totalOutstanding = 2000.0,
                        collectionRatePercent = 76
                    ),
                    recentInvoices = emptyList(),
                    activeSubscriptions = emptyList(),
                    clients = emptyList(),
                    orders = emptyList(),
                    ownerAvailableBalance = 4200.0,
                    onNavigateToInvoices = {},
                    onNavigateToClients = {},
                    onNavigateToSubscriptions = {},
                    onNavigateToPayouts = {},
                    onMarkAsPaid = {},
                    onRecordPayment = { _, _, _, _, _ -> },
                    onDeleteInvoice = {},
                    onGenerateFromSubscription = {},
                    onSaveInvoice = { _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_payout_beneficiary_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Jürgen Paul Westerveld").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("ING Bank N.V. • NL43 INGB 0006 3721 46").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("BIC: INGBNL2A • EPI/Wero Active").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("revenue_chart_card").performScrollTo().assertIsDisplayed()
    }
}
