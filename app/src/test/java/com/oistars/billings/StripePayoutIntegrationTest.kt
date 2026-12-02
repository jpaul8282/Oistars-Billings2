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
import java.net.URLDecoder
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
    fun `stripe key validation rejects placeholders and publishable keys`() {
        assertFalse(StripeHelpers.isValidStripeSecretKey(null))
        assertFalse(StripeHelpers.isValidStripeSecretKey(""))
        assertFalse(StripeHelpers.isValidStripeSecretKey("STRIPE_SECRET_KEY_PLACEHOLDER"))
        assertFalse(StripeHelpers.isValidStripeSecretKey("pk_test_51ABC123"))
        assertFalse(StripeHelpers.isValidStripeSecretKey("sk_test_PLACEHOLDER"))

        assertTrue(StripeHelpers.isValidStripeSecretKey("sk_test_51ExampleSecret"))
        assertTrue(StripeHelpers.isValidStripeSecretKey("sk_live_51ExampleSecret"))
        assertTrue(StripeHelpers.isValidStripeSecretKey("rk_live_51ExampleRestricted"))

        assertFalse(StripeHelpers.isLiveStripeKey("sk_test_51ExampleSecret"))
        assertTrue(StripeHelpers.isLiveStripeKey("sk_live_51ExampleSecret"))
        assertTrue(StripeHelpers.isLiveStripeKey("rk_live_51ExampleRestricted"))

        assertNull(StripeHelpers.validConnectAccountId("STRIPE_CONNECT_ACCOUNT_ID_PLACEHOLDER"))
        assertNull(StripeHelpers.validConnectAccountId("invalid_acct"))
        assertEquals("acct_1OistarsTest", StripeHelpers.validConnectAccountId(" acct_1OistarsTest "))
    }

    @Test
    fun `ing bank credential and status helpers validate placeholders and map statuses`() {
        assertFalse(IngBankHelpers.isIngConfigured(null, null))
        assertFalse(IngBankHelpers.isIngConfigured("ING_CLIENT_ID_PLACEHOLDER", "secret"))
        assertFalse(IngBankHelpers.isIngConfigured("client_123", "ING_CLIENT_SECRET_PLACEHOLDER"))
        assertTrue(IngBankHelpers.isIngConfigured("ing_client_abc", "ing_secret_xyz"))

        assertEquals("NL43INGB0006372146", IngBankHelpers.normalizeIban("NL43 INGB 0006 3721 46"))
        assertEquals(PayoutStatus.COMPLETED, IngBankHelpers.mapIngStatus("ACSC"))
        assertEquals(PayoutStatus.PROCESSING, IngBankHelpers.mapIngStatus("ACCP"))
        assertEquals(PayoutStatus.FAILED, IngBankHelpers.mapIngStatus("RJCT"))
        assertTrue(IngBankHelpers.sha256DigestHeader("{}").startsWith("SHA-256="))

        assertTrue(IngBankHelpers.requiresMtlsClientCert("https://api.sandbox.ing.com"))
        assertTrue(IngBankHelpers.requiresMtlsClientCert("https://api.ing.com"))
        assertFalse(IngBankHelpers.requiresMtlsClientCert("http://127.0.0.1:8080"))
    }

    @Test
    fun `ing live balance sync handles missing mTLS client certificate gracefully`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val service = PayoutLiveService(
            context = context,
            backendBaseUrl = "http://127.0.0.1:1",
            stripeApiBase = "http://127.0.0.1:1/v1",
            stripeKeyOverride = "STRIPE_SECRET_KEY_PLACEHOLDER",
            ingApiBase = "https://api.sandbox.ing.com",
            ingClientIdOverride = "ing_client_only",
            ingClientSecretOverride = "ing_secret_only",
            ingTlsCertOverride = "ING_TLS_CERT_PEM_PLACEHOLDER",
            ingTlsKeyOverride = "ING_TLS_KEY_PEM_PLACEHOLDER"
        )

        val res = service.fetchLiveIngAccountBalance("jurgen-westerveld")
        assertTrue("Expected graceful success result when mTLS cert is missing", res.isSuccess)
        val state = res.getOrThrow()
        assertFalse(state.isConfigured)
        assertNull(state.errorMessage)
        assertTrue(state.statusMessage.contains("mTLS", ignoreCase = true))
        assertEquals("ING mTLS Needed", service.gatewayStatus.value.ingModeLabel)
    }

    @Test
    fun `stripe cents conversion avoids floating point precision errors`() {
        assertEquals(0L, StripeHelpers.eurosToStripeCents(0.0))
        assertEquals(0L, StripeHelpers.eurosToStripeCents(-15.0))
        assertEquals(1999L, StripeHelpers.eurosToStripeCents(19.99))
        assertEquals(245050L, StripeHelpers.eurosToStripeCents(2450.50))
    }

    @Test
    fun `stripe payout statuses map cleanly to app PayoutStatus`() {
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
            notes = "Stripe Payout (po_1QStripeTest999) • Status: in_transit • Method: instant",
            stripePayoutId = "po_1QStripeTest999",
            stripeBalanceTxId = "txn_1QBalanceTx888",
            stripeArrivalDate = 1775000015000L,
            stripeDestinationBankId = "ba_1IngNl43Bank",
            providerRail = "STRIPE"
        )

        val ingPayout = PayoutEntity(
            id = "ING-SEPA-9001",
            ownerId = "jurgen-westerveld",
            ownerName = "Jurgen Paul Westerveld",
            amount = 880.00,
            currency = "EUR",
            status = PayoutStatus.PROCESSING.name,
            payoutSpeed = PayoutSpeed.ING_SEPA_INSTANT.name,
            reference = "ING Direct SEPA Transfer",
            ingTransactionId = "ING-SEPA-9001",
            providerRail = "ING"
        )

        db.payoutDao().insertPayout(stripePayout)
        db.payoutDao().insertPayout(ingPayout)

        val loaded = db.payoutDao().getPayoutById("po_1QStripeTest999")
        assertNotNull(loaded)
        assertTrue(loaded!!.isStripePayout)
        assertEquals("po_1QStripeTest999", loaded.stripePayoutId)
        assertEquals("ba_1IngNl43Bank", loaded.stripeDestinationBankId)

        val loadedIng = db.payoutDao().getPayoutById("ING-SEPA-9001")
        assertNotNull(loadedIng)
        assertTrue(loadedIng!!.isIngPayout)
        assertEquals("ING-SEPA-9001", loadedIng.ingTransactionId)
        assertEquals(PayoutSpeed.ING_SEPA_INSTANT, loadedIng.speed)

        db.close()
    }

    @Test
    fun `live stripe service fetches balance account external banks and payouts over HTTP`() = runBlocking {
        val observedHeaders = mutableListOf<String>()
        val stripeServer = startServer { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization").orEmpty()
            val acct = exchange.requestHeaders.getFirst("Stripe-Account").orEmpty()
            observedHeaders.add("${exchange.requestURI.path}|$auth|$acct")
            when (exchange.requestURI.path) {
                "/v1/balance" -> 200 to """
                    {
                      "object": "balance",
                      "available": [{"amount": 425050, "currency": "eur"}],
                      "pending": [{"amount": 68000, "currency": "eur"}]
                    }
                """.trimIndent()
                "/v1/accounts/acct_1TestConnect" -> 200 to """
                    {
                      "id": "acct_1TestConnect",
                      "email": "westerveldjp@gmail.com",
                      "payouts_enabled": true,
                      "external_accounts": {
                        "data": [{"id": "ba_1IngPrimary", "object": "bank_account", "bank_name": "ING Bank N.V.", "last4": "2146", "currency": "eur", "default_for_currency": true}]
                      },
                      "settings": {
                        "payouts": { "schedule": { "interval": "daily" } }
                      }
                    }
                """.trimIndent()
                "/v1/payouts" -> 200 to """
                    {
                      "object": "list",
                      "data": [
                        {
                          "id": "po_1LiveSync001",
                          "amount": 125000,
                          "currency": "eur",
                          "status": "paid",
                          "method": "instant",
                          "created": 1775000000,
                          "arrival_date": 1775000010,
                          "balance_transaction": "txn_1LiveSync001",
                          "description": "Weekly Owner Settlement"
                        }
                      ]
                    }
                """.trimIndent()
                else -> 404 to """{"error":{"message":"Not found"}}"""
            }
        }

        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val service = PayoutLiveService(
                context = context,
                backendBaseUrl = "http://127.0.0.1:1",
                stripeApiBase = "http://127.0.0.1:${stripeServer.address.port}/v1",
                stripeKeyOverride = "sk_test_51LiveHttpTest",
                connectAccountOverride = "acct_1TestConnect"
            )

            val result = service.fetchLiveStripeBalanceAndPayouts("jurgen-westerveld")
            assertTrue("Expected live Stripe fetch to succeed", result.isSuccess)

            val payouts = result.getOrThrow()
            assertEquals(1, payouts.size)
            assertEquals("po_1LiveSync001", payouts[0].stripePayoutId)

            val state = service.stripeBalanceState.value
            assertTrue(state.isConfigured)
            assertEquals("ba_1IngPrimary", state.defaultBankAccountId)
            assertEquals(1, state.externalBanks.size)
            assertEquals("ING Bank N.V.", state.bankName)
            assertEquals("2146", state.ibanLast4)
            assertTrue(observedHeaders.any { it == "/v1/balance|Bearer sk_test_51LiveHttpTest|acct_1TestConnect" })
        } finally {
            stripeServer.stop(0)
        }
    }

    @Test
    fun `live stripe payout initiation posts cents destination bank and handles rejection`() = runBlocking {
        var capturedFormBody = ""
        var returnError = false
        val stripeServer = startServer { exchange ->
            if (exchange.requestURI.path == "/v1/payouts" && exchange.requestMethod == "POST") {
                capturedFormBody = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
                if (returnError) {
                    402 to """{"error":{"code":"balance_insufficient","message":"Insufficient funds in your Stripe account"}}"""
                } else {
                    200 to """
                        {
                          "id": "po_1CreatedLive99",
                          "amount": 12550,
                          "currency": "eur",
                          "status": "in_transit",
                          "method": "instant",
                          "created": 1775001000,
                          "arrival_date": 1775001015,
                          "balance_transaction": "txn_1CreatedLive99",
                          "description": "Live Stripe Test Transfer"
                        }
                    """.trimIndent()
                }
            } else if (exchange.requestURI.path == "/v1/payouts/po_1CreatedLive99/cancel" && exchange.requestMethod == "POST") {
                200 to """{"id": "po_1CreatedLive99", "status": "canceled"}"""
            } else {
                404 to """{"error":{"message":"Not found"}}"""
            }
        }

        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val service = PayoutLiveService(
                context = context,
                backendBaseUrl = "http://127.0.0.1:1",
                stripeApiBase = "http://127.0.0.1:${stripeServer.address.port}/v1",
                stripeKeyOverride = "sk_live_51RealKeyTest"
            )

            val draft = PayoutEntity(
                id = "PO-DRAFT-1",
                amount = 125.50,
                payoutSpeed = PayoutSpeed.STRIPE_INSTANT.name,
                reference = "Live Stripe Test Transfer",
                stripeDestinationBankId = "ba_1IngNl43Verify",
                providerRail = "STRIPE"
            )

            val successRes = service.initiateLivePayout("jurgen-westerveld", draft)
            assertTrue("Expected Stripe payout creation to succeed", successRes.isSuccess)
            val created = successRes.getOrThrow()
            assertEquals("po_1CreatedLive99", created.id)
            assertEquals("ba_1IngNl43Verify", created.stripeDestinationBankId)

            val decodedForm = URLDecoder.decode(capturedFormBody, "UTF-8")
            assertTrue(decodedForm.contains("amount=12550"))
            assertTrue(decodedForm.contains("currency=eur"))
            assertTrue(decodedForm.contains("method=instant"))
            assertTrue(decodedForm.contains("destination=ba_1IngNl43Verify"))

            val cancelRes = service.cancelLivePayout("jurgen-westerveld", created.id, created.stripePayoutId)
            assertTrue(cancelRes.isSuccess)

            returnError = true
            val failRes = service.initiateLivePayout("jurgen-westerveld", draft)
            assertTrue("Expected Stripe 402 to fail", failRes.isFailure)
            assertTrue(failRes.exceptionOrNull()?.message?.contains("Insufficient funds") == true)
        } finally {
            stripeServer.stop(0)
        }
    }

    @Test
    fun `live ing open banking service performs oauth balance sync and sepa credit transfer`() = runBlocking {
        var capturedPaymentBody = ""
        var rejectPayment = false
        val ingServer = startServer { exchange ->
            val clientIdHeader = exchange.requestHeaders.getFirst("X-ING-Client-ID").orEmpty()
            val digestHeader = exchange.requestHeaders.getFirst("Digest").orEmpty()
            assertTrue("Expected Digest header", digestHeader.startsWith("SHA-256="))
            assertEquals("ing_live_client_01", clientIdHeader)

            when (exchange.requestURI.path) {
                "/oauth2/token" -> 200 to """{"access_token":"ing_tok_9988","token_type":"Bearer","expires_in":900}"""
                "/v3/accounts" -> 200 to """
                    {
                      "accounts": [
                        {
                          "resourceId": "acct-ing-nl43",
                          "iban": "NL43INGB0006372146",
                          "name": "Oistars International B.V.",
                          "currency": "EUR"
                        }
                      ]
                    }
                """.trimIndent()
                "/v3/accounts/acct-ing-nl43/balances" -> 200 to """
                    {
                      "balances": [
                        {"balanceType": "CLBD", "balanceAmount": {"amount": "14200.50", "currency": "EUR"}},
                        {"balanceType": "ITAV", "balanceAmount": {"amount": "13950.25", "currency": "EUR"}}
                      ]
                    }
                """.trimIndent()
                "/payment-initiation/sepa-credit-transfers" -> {
                    capturedPaymentBody = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
                    if (rejectPayment) {
                        422 to """{"tppMessages":[{"text":"Insufficient balance on ING debtor IBAN"}]}"""
                    } else {
                        201 to """{"paymentId":"ING-PAY-7744","transactionStatus":"ACSP"}"""
                    }
                }
                else -> 404 to """{"message":"Not found"}"""
            }
        }

        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val service = PayoutLiveService(
                context = context,
                backendBaseUrl = "http://127.0.0.1:1",
                stripeApiBase = "http://127.0.0.1:1/v1",
                stripeKeyOverride = "STRIPE_SECRET_KEY_PLACEHOLDER",
                ingApiBase = "http://127.0.0.1:${ingServer.address.port}",
                ingClientIdOverride = "ing_live_client_01",
                ingClientSecretOverride = "ing_live_secret_01"
            )

            val balRes = service.fetchLiveIngAccountBalance("jurgen-westerveld")
            assertTrue("Expected ING balance sync to succeed", balRes.isSuccess)
            val ingState = balRes.getOrThrow()
            assertTrue(ingState.isConfigured)
            assertEquals("acct-ing-nl43", ingState.accountId)
            assertEquals(14200.50, ingState.bookedBalanceEur, 0.001)
            assertEquals(13950.25, ingState.availableBalanceEur, 0.001)

            val ingDraft = PayoutEntity(
                id = "PO-ING-1",
                amount = 650.00,
                payoutSpeed = PayoutSpeed.ING_SEPA_INSTANT.name,
                reference = "Owner Settlement ING Direct",
                providerRail = "ING"
            )
            val payRes = service.initiateLivePayout("jurgen-westerveld", ingDraft)
            assertTrue("Expected ING SEPA initiation to succeed", payRes.isSuccess)
            val paid = payRes.getOrThrow()
            assertEquals("ING-PAY-7744", paid.ingTransactionId)
            assertEquals("ING", paid.providerRail)
            assertTrue(capturedPaymentBody.contains("\"amount\":\"650.00\""))
            assertTrue(capturedPaymentBody.contains("NL43INGB0006372146"))

            rejectPayment = true
            val failRes = service.initiateLivePayout("jurgen-westerveld", ingDraft)
            assertTrue("Expected ING rejection to fail cleanly", failRes.isFailure)
        } finally {
            ingServer.stop(0)
        }
    }

    @Test
    fun `backend proxy live feed health probe and stripe plus ing endpoints work end to end`() = runBlocking {
        val backendServer = startServer { exchange ->
            when (exchange.requestURI.path) {
                "/api/payouts/live-feed" -> 200 to """{"success":true,"gatewayOnline":true,"payouts":[],"webhooks":[]}"""
                "/api/stripe/balance" -> 200 to """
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
                "/api/stripe/payouts" -> 200 to """
                    {
                      "configured": true,
                      "count": 1,
                      "payouts": [
                        {
                          "id": "po_Backend01",
                          "ownerId": "jurgen-westerveld",
                          "ownerName": "Jurgen Paul Westerveld",
                          "amount": 500.0,
                          "currency": "EUR",
                          "status": "COMPLETED",
                          "payoutSpeed": "STRIPE_STANDARD",
                          "stripePayoutId": "po_Backend01",
                          "stripeBalanceTxId": "txn_Backend01",
                          "providerRail": "STRIPE"
                        }
                      ]
                    }
                """.trimIndent()
                "/api/ing/accounts" -> 200 to """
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
                else -> 404 to """{"error":"not found"}"""
            }
        }

        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val service = PayoutLiveService(
                context = context,
                backendBaseUrl = "http://127.0.0.1:${backendServer.address.port}",
                stripeApiBase = "http://127.0.0.1:1/v1",
                stripeKeyOverride = "STRIPE_SECRET_KEY_PLACEHOLDER"
            )

            val syncRes = service.fetchLiveStripeBalanceAndPayouts("jurgen-westerveld")
            assertTrue(syncRes.isSuccess)
            assertEquals("ba_BackendPrimary", service.stripeBalanceState.value.defaultBankAccountId)

            val ingRes = service.fetchLiveIngAccountBalance("jurgen-westerveld")
            assertTrue(ingRes.isSuccess)
            assertFalse(ingRes.getOrThrow().isSandbox)
            assertEquals(9450.0, ingRes.getOrThrow().availableBalanceEur, 0.001)

            val healthRes = service.probeGatewayHealth("jurgen-westerveld")
            assertTrue(healthRes.isSuccess)
            val gateway = healthRes.getOrThrow()
            assertTrue(gateway.isConnected)
            assertTrue(gateway.stripeConnected)
            assertTrue(gateway.ingConnected)
            assertEquals("Stripe Live", gateway.stripeModeLabel)
            assertEquals("ING Live", gateway.ingModeLabel)
        } finally {
            backendServer.stop(0)
        }
    }

    @Test
    fun `stripe publishable key validation distinguishes live test and placeholder keys`() {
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
    }

    @Test
    fun `createCustomerPaymentIntent mints clientSecret via direct Stripe REST and fails safely without secret or publishable key`() = runBlocking {
        var capturedFormBody = ""
        val stripeServer = startServer { exchange ->
            if (exchange.requestURI.path == "/v1/payment_intents" && exchange.requestMethod == "POST") {
                capturedFormBody = exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)
                200 to """
                    {
                      "id": "pi_3CustomerLiveTest01",
                      "client_secret": "pi_3CustomerLiveTest01_secret_9988abc",
                      "amount": 30129,
                      "currency": "eur",
                      "status": "requires_payment_method"
                    }
                """.trimIndent()
            } else {
                404 to """{"error":{"message":"Not found"}}"""
            }
        }

        try {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val service = PayoutLiveService(
                context = context,
                backendBaseUrl = "http://127.0.0.1:1",
                stripeApiBase = "http://127.0.0.1:${stripeServer.address.port}/v1",
                stripeKeyOverride = "sk_live_51TestSecretKey1234",
                stripePublishableKeyOverride = "pk_live_51TestPublishableKey9999"
            )

            assertTrue(service.stripePublishableState.value.isPublishableConfigured)
            assertTrue(service.stripePublishableState.value.isLiveMode)
            assertEquals("Stripe Live Ready", service.stripePublishableState.value.modeLabel)

            val res = service.createCustomerPaymentIntent(
                userId = "jurgen-westerveld",
                amount = 301.29,
                currency = "EUR",
                description = "Oistars Store Order ORD-001",
                customerEmail = "buyer@oistars.nl",
                orderId = "ORD-001"
            )
            assertTrue("Expected PaymentIntent creation to succeed", res.isSuccess)
            val intent = res.getOrThrow()
            assertEquals("pi_3CustomerLiveTest01", intent.paymentIntentId)
            assertEquals("pi_3CustomerLiveTest01_secret_9988abc", intent.clientSecret)
            assertEquals("pk_live_51TestPublishableKey9999", intent.publishableKey)
            assertEquals(301.29, intent.amount, 0.001)
            assertTrue(intent.isLiveMode)

            val decoded = URLDecoder.decode(capturedFormBody, "UTF-8")
            assertTrue(decoded.contains("amount=30129"))
            assertTrue(decoded.contains("currency=eur"))
            assertTrue(decoded.contains("automatic_payment_methods[enabled]=true"))
            assertTrue(decoded.contains("metadata[orderId]=ORD-001"))

            // Refuses when publishable key is missing/placeholder
            val missingPubService = PayoutLiveService(
                context = context,
                backendBaseUrl = "http://127.0.0.1:1",
                stripeApiBase = "http://127.0.0.1:${stripeServer.address.port}/v1",
                stripeKeyOverride = "sk_live_51TestSecretKey1234",
                stripePublishableKeyOverride = "STRIPE_PUBLISHABLE_KEY_PLACEHOLDER"
            )
            val missingPubRes = missingPubService.createCustomerPaymentIntent(
                userId = "jurgen-westerveld",
                amount = 50.0,
                description = "Should fail without pk"
            )
            assertTrue("Expected failure when publishable key is missing", missingPubRes.isFailure)

            // Refuses when secret key and backend are both missing
            val missingSecretService = PayoutLiveService(
                context = context,
                backendBaseUrl = "http://127.0.0.1:1",
                stripeApiBase = "http://127.0.0.1:${stripeServer.address.port}/v1",
                stripeKeyOverride = "STRIPE_SECRET_KEY_PLACEHOLDER",
                stripePublishableKeyOverride = "pk_live_51TestPublishableKey9999"
            )
            val missingSecretRes = missingSecretService.createCustomerPaymentIntent(
                userId = "jurgen-westerveld",
                amount = 50.0,
                description = "Should fail without sk or backend"
            )
            assertTrue("Expected failure when secret key & backend unavailable", missingSecretRes.isFailure)
        } finally {
            stripeServer.stop(0)
        }
    }

    @Test
    fun `createCustomerPaymentIntent and createStripeCheckoutSession work via Cloud Functions backend proxy`() = runBlocking {
        val backendServer = startServer { exchange ->
            when (exchange.requestURI.path) {
                "/api/stripe/payment-intents" -> 201 to """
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
                "/api/stripe/checkout-sessions" -> 201 to """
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
            val service = PayoutLiveService(
                context = context,
                backendBaseUrl = "http://127.0.0.1:${backendServer.address.port}",
                stripeApiBase = "http://127.0.0.1:1/v1",
                stripeKeyOverride = "STRIPE_SECRET_KEY_PLACEHOLDER",
                stripePublishableKeyOverride = "pk_live_51ProxyPublishableKey1234"
            )

            val piRes = service.createCustomerPaymentIntent(
                userId = "jurgen-westerveld",
                amount = 149.50,
                currency = "EUR",
                description = "Invoice INV-2026-01",
                invoiceId = "INV-2026-01"
            )
            assertTrue(piRes.isSuccess)
            val pi = piRes.getOrThrow()
            assertEquals("pi_3ProxyIntent01", pi.paymentIntentId)
            assertTrue(pi.viaBackendProxy)
            assertTrue(pi.isLiveMode)

            val csRes = service.createStripeCheckoutSession(
                userId = "jurgen-westerveld",
                amount = 149.50,
                currency = "EUR",
                productName = "Invoice INV-2026-01",
                invoiceId = "INV-2026-01"
            )
            assertTrue(csRes.isSuccess)
            assertEquals("cs_live_ProxySession01", csRes.getOrThrow().sessionId)
            assertTrue(csRes.getOrThrow().url.startsWith("https://checkout.stripe.com"))
        } finally {
            backendServer.stop(0)
        }
    }
}
