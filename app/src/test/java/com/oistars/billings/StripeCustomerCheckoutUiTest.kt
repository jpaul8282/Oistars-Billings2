package com.oistars.billings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.local.InvoiceEntity
import com.example.data.model.Cart
import com.example.data.model.CartItem
import com.example.data.model.InvoiceStatus
import com.example.data.model.Product
import com.example.data.service.StripePublishableConfigState
import com.example.ui.screens.CartCheckoutBottomSheet
import com.example.ui.screens.InvoiceDetailSheet
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StripeCustomerCheckoutUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `store cart bottom sheet displays Stripe readiness badge and invokes Pay with Stripe callback`() {
        var stripeClicked = false
        var capturedName = ""
        var capturedEmail = ""

        val cart = Cart(
            userId = "jurgen-westerveld",
            items = listOf(
                CartItem(
                    productId = Product.defaultCatalog().first().id,
                    productName = "Enterprise Cloud Hosting",
                    quantity = 1,
                    priceAtTime = 249.0,
                    category = "Infrastructure"
                )
            )
        )

        val pubState = StripePublishableConfigState(
            isPublishableConfigured = true,
            isSecretConfigured = true,
            isLiveMode = true,
            maskedPublishableKey = "pk_live_51Ty••••xAhU",
            modeLabel = "Stripe Live Ready",
            statusMessage = "Stripe PaymentSheet ready"
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                CartCheckoutBottomSheet(
                    cart = cart,
                    onDismiss = {},
                    onUpdateQuantity = { _, _ -> },
                    onRemoveItem = {},
                    onClearCart = {},
                    onCheckout = { _, _, _ -> },
                    stripePublishableState = pubState,
                    isProcessingStripeCheckout = false,
                    onPayWithStripe = { name, email, _ ->
                        stripeClicked = true
                        capturedName = name
                        capturedEmail = email
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("cart_loyalty_points_tracker").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("+2490 pts").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("stripe_checkout_readiness_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Stripe PaymentSheet (Stripe Live Ready)").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_pay_with_stripe_cart").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue(stripeClicked)
        assertEquals("Jurgen Paul Westerveld", capturedName)
        assertEquals("westerveldjp@gmail.com", capturedEmail)
    }

    @Test
    fun `invoice detail sheet displays Pay via Stripe button for unpaid invoice and hides it when paid`() {
        var paidInvoiceId: String? = null
        val unpaidInvoice = InvoiceEntity(
            id = "INV-STRIPE-100",
            clientId = "CLI-1",
            clientName = "Acme NL B.V.",
            clientEmail = "ap@acme.nl",
            status = InvoiceStatus.PENDING.name,
            totalAmount = 605.0,
            amountPaid = 0.0
        )

        val pubState = StripePublishableConfigState(
            isPublishableConfigured = true,
            isSecretConfigured = true,
            isLiveMode = true,
            maskedPublishableKey = "pk_live_51Ty••••xAhU",
            modeLabel = "Stripe Live Ready"
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                InvoiceDetailSheet(
                    invoice = unpaidInvoice,
                    onDismiss = {},
                    onMarkAsPaid = {},
                    onRecordPayment = { _, _, _, _, _ -> },
                    onDelete = {},
                    stripePublishableState = pubState,
                    onPayWithStripe = { paidInvoiceId = it.id }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_pay_invoice_stripe").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("INV-STRIPE-100", paidInvoiceId)
    }

    @Test
    fun `invoice detail sheet hides Pay via Stripe button when invoice is already paid`() {
        val paidInvoice = InvoiceEntity(
            id = "INV-STRIPE-PAID",
            clientId = "CLI-1",
            clientName = "Acme NL B.V.",
            clientEmail = "ap@acme.nl",
            status = InvoiceStatus.PAID.name,
            totalAmount = 605.0,
            amountPaid = 605.0
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                InvoiceDetailSheet(
                    invoice = paidInvoice,
                    onDismiss = {},
                    onMarkAsPaid = {},
                    onRecordPayment = { _, _, _, _, _ -> },
                    onDelete = {},
                    stripePublishableState = StripePublishableConfigState(isPublishableConfigured = true, isLiveMode = true),
                    onPayWithStripe = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_pay_invoice_stripe").assertDoesNotExist()
    }
}
