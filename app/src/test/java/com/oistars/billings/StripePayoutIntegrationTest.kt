package com.oistars.billings

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.PayoutEntity
import com.example.data.local.PayoutSpeed
import com.example.data.local.PayoutStatus
import com.example.data.service.IngBankHelpers
import com.example.data.service.PayoutLiveService
import com.example.data.service.StripeHelpers
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StripePayoutIntegrationTest {

    private fun startServer(handler: (HttpExchange) -> Pair<Int, String>): HttpServer {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val (code, body) = handler(exchange)
            val bytes = body.toByteArray(StandardCharsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        return server
    }

    @Test
    fun `publishable key validation rejects secret keys and placeholders`() {
        assertFalse(StripeHelpers.isValidPublishableKey(null))
        assertFalse(StripeHelpers.isValidPublishableKey(""))
        assertFalse(StripeHelpers.isValidPublishableKey("STRIPE_PUBLISHABLE_KEY_PLACEHOLDER"))
        assertFalse(StripeHelpers.isValidPublishableKey("pk_live_PLACEHOLDER_key"))
        assertFalse(StripeHelpers.isValidPublishableKey("sk_live_51InvalidForClient"))
        assertFalse(StripeHelpers.isValidPublishableKey("pk_test_short"))

        assertTrue(StripeHelpers.isValidPublishableKey("pk_test_51ExamplePublishableKey1234"))
        assertTrue(StripeHelpers.isValidPublishableKey("pk_live_51ExamplePublishableKey5678"))
        assertFalse(StripeHelpers.isLivePublishableKey("pk_test_51ExamplePublishableKey1234"))
        assertTrue(StripeHelpers.isLivePublishableKey("pk_live_51ExamplePublishableKey5678"))

        val masked = StripeHelpers.maskPublishableKey("pk_live_51ExamplePublishableKey5678")
        assertTrue(masked.startsWith("pk_live_51Ex"))
        assertTrue(masked.endsWith("5678"))
        assertEquals("Not Configured", StripeHelpers.maskPublishableKey("STRIPE_PUBLISHABLE_KEY_PLACEHOLDER"))

        assertNull(StripeHelpers.validConnectAccountId("STRIPE_CONNECT_ACCOUNT_ID_PLACEHOLDER"))
        assertEquals("acct_1OistarsTest", StripeHelpers.validConnectAccountId(" acct_1OistarsTest "))
    }

    @Test
    fun `ing bank helpers normalize and mask IBANs and map statuses`() {
        assertEquals("NL43INGB0006372146", IngBankHelpers.normalizeIban("NL43 INGB 0006 3721 46"))
        val masked = IngBankHelpers.maskIban("NL43INGB0006372146")
        assertTrue(masked.startsWith("NL43"))
        assertTrue(masked.endsWith("2146"))
        assertFalse(masked.contains("000637"))

        assertEquals(PayoutStatus.COMPLETED, IngBankHelpers.mapIngStatus("ACSC"))
        assertEquals(PayoutStatus.PROCESSING, IngBankHelpers.mapIngStatus("ACCP"))
        assertEquals(PayoutStatus.FAILED, IngBankHelpers.mapIngStatus("RJCT"))
        assertTrue(IngBankHelpers.sha256DigestHeader("{}").startsWith("SHA-256="))
    }

    @Test
    fun `stripe cents conversion and status mapping are exact`() {
        assertEquals(0L, StripeHelpers.eurosToStripeCents(0.0))
        assertEquals(0L, StripeHelpers.eurosToStripeCents(-15.0))
        assertEquals(1999L, StripeHelpers.eurosToStripeCents(19.99))
        assertEquals(245050L, StripeHelpers.eurosToStripeCents(2450.50))

        assertEquals(PayoutStatus.COMPLETED, StripeHelpers.mapStripeStatus("paid"))
        assertEquals(PayoutStatus.PROCESSING, StripeHelpers.mapStripeStatus("pending"))
        assertEquals(PayoutStatus.PROCESSING, StripeHelpers.mapStripeStatus("in_transit"))
        assertEquals(PayoutStatus.CANCELLED, StripeHelpers.mapStripeStatus("canceled"))
        assertEquals(PayoutStatus.FAILED, StripeHelpers.mapStripeStatus("failed"))
    }

    @Test
    fun `room database v5 persists and retrieves stripe and ing payout metadata`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val stripePayout = PayoutEntity(
            id = "po_1QStripeTest999",
            ownerId = "jurgen-westerveld",
            ownerName = "Jurgen Paul Westerveld",
            amount = 1425.75,
            currency = "EUR",
            fee = 0.0,
            netAmount = 1425.75,
            status = PayoutStatus.PROCESSING.name,
            destinationBank = "ING Bank N.V.",
            destinationIban = "NL43 INGB 0006 3721 46",
            destinationBic = "INGBNL2A",
            payoutSpeed = PayoutSpeed.STRIPE_INSTANT.name,
            reference = "Stripe Instant Owner Draw",
            initiatedAt = 1775000000000L,
            estimatedArrivalAt = 1775000015000L,
            completedAt = null,
            notes = "Stripe Payout (po_1QStripeTest999)",
            stripePayoutId = "po_1QStripeTest999",
            stripeBalanceTxId = "txn_1QBalanceTx888",
            stripeArrivalDate = 1775000015000L,
            stripeDestinationBankId = "ba_1IngNl43Bank",
            providerRail = "STRIPE"
        )

        db.payoutDao().insertPayout(stripePayout)
        val loaded = db.payoutDao().getPayoutById("po_1QStripeTest999")
        assertNotNull(loaded)
        assertTrue(loaded!!.isStripePayout)
        assertEquals("po_1QStripeTest999", loaded.stripePayoutId)
        assertEquals("ba_1IngNl43Bank", loaded.stripeDestinationBankId)
        db.close()
    }

    @Test
    fun `authenticated backend proxy enforces Firebase Bearer token never sends x-stripe-key and supports idempotency and reconciliation`() = runBlocking {
        val observedRequests = mutableListOf<String>()
        var sawSecretHeader = false
        var sawBearerToken = false
        var sawIdempotencyKey = false

        val backendServer = startServer { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization").orEmpty()
            val idem = exchange.requestHeaders.getFirst("Idempotency-Key").orEmpty()
            if (exchange.requestHeaders.containsKey("x-stripe-key") ||
                exchange.requestHeaders.containsKey("x-ing-client-secret")
            ) {
                sawSecretHeader = true
            }
            if (auth == "Bearer firebase-test-id-token") {
                sawBearerToken = true
            }
            if (idem.isNotBlank()) {
                sawIdempotencyKey = true
            }
            observedRequests.add("${exchange.requestMethod} ${exchange.requestURI.path}")

            if (auth != "Bearer firebase-test-id-token") {
                return@startServer 401 to """{"error":"Unauthorized"}"""
            }

            when ("${exchange.requestMethod} ${exchange.requestURI.path}") {
                "GET /api/stripe/balance" -> 200 to """
                    {
                      "configured": true,
                      "mode": "live",
                      "availableEur": 8900.25,
                      "pendingEur": 310.0,
                      "accountId": "acct_BackendProxy01",
                      "payoutsEnabled": true,
                      "bankName": "ING Bank N.V.",
                      "ibanLast4": "2146",
                      "defaultBankAccountId": "ba_BackendPrimary",
                      "scheduleInterval": "manual"
                    }
                """.trimIndent()
                "GET /api/stripe/payouts" -> 200 to """
                    {
                      "configured": true,
                      "count": 1,
                      "payouts": [
                        {
                          "id": "po_Backend01",
                          "ownerId": "alice_uid",
                          "ownerName": "Alice Owner",
                          "amount": 500.0,
                          "currency": "EUR",
                          "status": "PROCESSING",
                          "payoutSpeed": "STRIPE_STANDARD",
                          "stripePayoutId": "po_Backend01",
                          "providerRail": "STRIPE"
                        }
                      ]
                    }
                """.trimIndent()
                "POST /api/stripe/payouts" -> 201 to """
                    {
                      "success": true,
                      "payout": {
                        "id": "po_CreatedAuth01",
                        "ownerId": "alice_uid",
                        "amount": 250.0,
                        "currency": "EUR",
                        "status": "PROCESSING",
                        "payoutSpeed": "STRIPE_INSTANT",
                        "stripePayoutId": "po_CreatedAuth01",
                        "providerRail": "STRIPE"
                      }
                    }
                """.trimIndent()
                "POST /api/stripe/payouts/po_CreatedAuth01/reconcile" -> 200 to """
                    {
                      "success": true,
                      "payout": {
                        "id": "po_CreatedAuth01",
                        "ownerId": "alice_uid",
                        "amount": 250.0,
                        "currency": "EUR",
                        "status": "COMPLETED",
                        "payoutSpeed": "STRIPE_INSTANT",
                        "stripePayoutId": "po_CreatedAuth01",
                        "providerRail": "STRIPE"
                      }
                    }
                """.trimIndent()
                "GET /api/ing/accounts" -> 200 to """
                    {
                      "configured": true,
                      "mode": "production",
                      "accountId": "acct-ing-proxy",
                      "iban": "NL43INGB0006372146",
                      "bic": "INGBNL2A",
                      "bankName": "ING Bank N.V.",
                      "bookedBalanceEur": 9800.0,
                      "availableBalanceEur": 9450.0,
                      "accountsCount": 1
                    }
                """.trimIndent()
                "GET /api/payouts/live-feed" -> 200 to """{"success":true,"gatewayOnline":true,"payouts":[],"webhooks":[]}"""
                "POST /api/stripe/payment-intents" -> 201 to """
                    {
                      "success": true,
                      "id": "pi_3ProxyIntent01",
                      "clientSecret": "pi_3ProxyIntent01_secret_xyz",
                      "publishableKey": "pk_live_51ProxyPublishableKey1234",
                      "amount": 149.50,
                      "currency": "EUR",
                      "status": "requires_payment_method",
                      "mode": "live"
                    }
                """.trimIndent()
                "POST /api/stripe/checkout-sessions" -> 201 to """
                    {
                      "success": true,
                      "sessionId": "cs_live_ProxySession01",
                      "url": "https://checkout.stripe.com/c/pay/cs_live_ProxySession01",
                      "amount": 149.50,
                      "currency": "EUR",
                      "status": "open"
                    }
                """.trimIndent()
                else -> 404 to """{"error":"not found"}"""
            }
        }

        try {
            val context = ApplicationProvider.getApplicationContext<Context>()

            // 1. Unauthenticated client fails before making unauthorized payout calls
            val unauthService = PayoutLiveService(
                context = context,
                backendBaseUrl = "http://127.0.0.1:${backendServer.address.port}",
                stripePublishableKeyOverride = "pk_live_51ProxyPublishableKey1234",
                authTokenProvider = { null }
            )
            val unauthPi = unauthService.createCustomerPaymentIntent(
                userId = "alice_uid",
                amount = 149.50,
                description = "Unauthenticated check"
            )
            assertTrue("Expected failure when Firebase auth token is missing", unauthPi.isFailure)

            // 2. Authenticated client uses Bearer token, sends Idempotency-Key, and never sends secret headers
            val service = PayoutLiveService(
                context = context,
                backendBaseUrl = "http://127.0.0.1:${backendServer.address.port}",
                stripePublishableKeyOverride = "pk_live_51ProxyPublishableKey1234",
                authTokenProvider = { "firebase-test-id-token" }
            )

            val syncRes = service.fetchLiveStripeBalanceAndPayouts("alice_uid")
            assertTrue(syncRes.isSuccess)
            assertEquals("ba_BackendPrimary", service.stripeBalanceState.value.defaultBankAccountId)

            val payoutRes = service.initiateLivePayout(
                userId = "alice_uid",
                payout = PayoutEntity(
                    id = "po_draft_1",
                    amount = 250.0,
                    payoutSpeed = PayoutSpeed.STRIPE_INSTANT.name,
                    providerRail = "STRIPE"
                ),
                idempotencyKey = "idem_android_001"
            )
            assertTrue(payoutRes.isSuccess)
            assertEquals("po_CreatedAuth01", payoutRes.getOrThrow().id)

            val recRes = service.reconcileStripePayout("alice_uid", "po_CreatedAuth01")
            assertTrue(recRes.isSuccess)
            assertEquals(PayoutStatus.COMPLETED.name, recRes.getOrThrow().status)

            val ingRes = service.fetchLiveIngAccountBalance("alice_uid")
            assertTrue(ingRes.isSuccess)
            assertEquals(9450.0, ingRes.getOrThrow().availableBalanceEur, 0.001)

            val piRes = service.createCustomerPaymentIntent(
                userId = "alice_uid",
                amount = 149.50,
                currency = "EUR",
                description = "Invoice INV-2026-01",
                invoiceId = "INV-2026-01"
            )
            assertTrue(piRes.isSuccess)
            assertEquals("pi_3ProxyIntent01", piRes.getOrThrow().paymentIntentId)
            assertTrue(piRes.getOrThrow().viaBackendProxy)

            val csRes = service.createStripeCheckoutSession(
                userId = "alice_uid",
                amount = 149.50,
                currency = "EUR",
                productName = "Invoice INV-2026-01",
                invoiceId = "INV-2026-01"
            )
            assertTrue(csRes.isSuccess)
            assertEquals("cs_live_ProxySession01", csRes.getOrThrow().sessionId)

            assertFalse("Client must never send secret headers", sawSecretHeader)
            assertTrue("Expected Firebase Bearer token", sawBearerToken)
            assertTrue("Expected Idempotency-Key on payout POST", sawIdempotencyKey)
        } finally {
            backendServer.stop(0)
        }
    }
}
