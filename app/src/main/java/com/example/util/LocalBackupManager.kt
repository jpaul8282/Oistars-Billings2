package com.example.util

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.local.BotConfigEntity
import com.example.data.local.BotOrderEntity
import com.example.data.local.BotPositionEntity
import com.example.data.local.BusinessProfileStore
import com.example.data.local.ClientEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PayoutEntity
import com.example.data.local.SecureFieldCipher
import com.example.data.local.SubscriptionEntity
import com.example.data.local.WalletEntity
import com.example.data.model.BusinessProfile
import com.example.data.model.Order
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupSummary(
    val clientsCount: Int,
    val invoicesCount: Int,
    val expensesCount: Int,
    val subscriptionsCount: Int,
    val paymentsCount: Int,
    val payoutsCount: Int,
    val ordersCount: Int,
    val tradingWalletsCount: Int = 0,
    val botOrdersCount: Int = 0,
    val botPositionsCount: Int = 0
)

/**
 * Passphrase-encrypted local JSON backup & restore for Oistars Billings.
 * Envelope format: PBKDF2WithHmacSHA256 (120,000 iterations, 16-byte random salt)
 * + AES-256-GCM (12-byte random IV, 128-bit auth tag).
 */
object LocalBackupManager {
    const val BACKUP_FORMAT = "oistars-billings-backup-v1"
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val MIN_PASSPHRASE_LENGTH = 6

    suspend fun exportEncryptedBackup(
        context: Context,
        database: AppDatabase,
        profileStore: BusinessProfileStore,
        destinationUri: Uri,
        passphrase: String
    ): Result<BackupSummary> = runCatching {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "Passphrase must be at least $MIN_PASSPHRASE_LENGTH characters."
        }
        val (plainJson, summary) = buildPlainBackupJson(database, profileStore.load())
        val envelope = encryptJsonEnvelope(plainJson, passphrase)
        val out = context.contentResolver.openOutputStream(destinationUri)
            ?: error("Unable to open backup destination")
        out.use { stream ->
            stream.write(envelope.toByteArray(Charsets.UTF_8))
        }
        summary
    }

    suspend fun restoreEncryptedBackup(
        context: Context,
        database: AppDatabase,
        profileStore: BusinessProfileStore,
        sourceUri: Uri,
        passphrase: String
    ): Result<BackupSummary> = runCatching {
        require(passphrase.isNotBlank()) { "Passphrase is required." }
        val input = context.contentResolver.openInputStream(sourceUri)
            ?: error("Unable to read backup file")
        val envelopeText = input.use { it.bufferedReader(Charsets.UTF_8).readText() }
        val plainJson = decryptJsonEnvelope(envelopeText, passphrase)
        applyPlainBackupJson(database, profileStore, plainJson)
    }

    internal fun encryptJsonEnvelope(plainJson: String, passphrase: String): String {
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { rng.nextBytes(it) }
        val key = deriveAesKey(passphrase, salt, PBKDF2_ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))

        return JSONObject().apply {
            put("format", BACKUP_FORMAT)
            put("iterations", PBKDF2_ITERATIONS)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("payload", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            put("exportedAt", System.currentTimeMillis())
        }.toString(2)
    }

    internal fun decryptJsonEnvelope(envelopeText: String, passphrase: String): String {
        val root = JSONObject(envelopeText)
        val format = root.optString("format", "")
        require(format == BACKUP_FORMAT) { "Unsupported backup file format." }
        val iterations = root.optInt("iterations", PBKDF2_ITERATIONS).coerceAtLeast(10_000)
        val salt = Base64.decode(root.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(root.getString("iv"), Base64.NO_WRAP)
        val payload = Base64.decode(root.getString("payload"), Base64.NO_WRAP)
        val key = deriveAesKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val decrypted = runCatching { cipher.doFinal(payload) }
            .getOrElse { error("Incorrect passphrase or corrupted backup file.") }
        return String(decrypted, Charsets.UTF_8)
    }

    private suspend fun buildPlainBackupJson(
        database: AppDatabase,
        profile: BusinessProfile
    ): Pair<String, BackupSummary> {
        val clients = database.clientDao().getAllClientsOnce()
        val invoices = database.invoiceDao().getAllInvoicesOnce()
        val subscriptions = database.subscriptionDao().getAllSubscriptionsOnce()
        val payments = database.paymentDao().getAllPaymentsOnce()
        val payouts = database.payoutDao().getAllPayoutsOnce().map {
            it.copy(destinationIban = SecureFieldCipher.decrypt(it.destinationIban))
        }
        val expenses = database.expenseDao().getAllExpensesOnce()
        val orders = database.orderDao().getAllOrdersOnce()
        val tradingWallets = database.walletDao().getAllWalletsOnce()
        val botConfig = database.botConfigDao().getConfigOnce()
        val botOrders = database.botOrderDao().getAllOrdersOnce()
        val botPositions = database.botPositionDao().getAllPositionsOnce()

        val root = JSONObject().apply {
            put("schemaVersion", 10)
            put("businessProfile", serializeProfile(profile))
            put("clients", JSONArray().apply { clients.forEach { put(serializeClient(it)) } })
            put("invoices", JSONArray().apply { invoices.forEach { put(serializeInvoice(it)) } })
            put("subscriptions", JSONArray().apply { subscriptions.forEach { put(serializeSubscription(it)) } })
            put("payments", JSONArray().apply { payments.forEach { put(serializePayment(it)) } })
            put("payouts", JSONArray().apply { payouts.forEach { put(serializePayout(it)) } })
            put("expenses", JSONArray().apply { expenses.forEach { put(serializeExpense(it)) } })
            put("orders", JSONArray().apply { orders.forEach { put(serializeOrder(it)) } })
            put("tradingWallets", JSONArray().apply { tradingWallets.forEach { put(serializeWallet(it)) } })
            botConfig?.let { put("botConfig", serializeBotConfig(it)) }
            put("botOrders", JSONArray().apply { botOrders.forEach { put(serializeBotOrder(it)) } })
            put("botPositions", JSONArray().apply { botPositions.forEach { put(serializeBotPosition(it)) } })
        }

        val summary = BackupSummary(
            clientsCount = clients.size,
            invoicesCount = invoices.size,
            expensesCount = expenses.size,
            subscriptionsCount = subscriptions.size,
            paymentsCount = payments.size,
            payoutsCount = payouts.size,
            ordersCount = orders.size,
            tradingWalletsCount = tradingWallets.size,
            botOrdersCount = botOrders.size,
            botPositionsCount = botPositions.size
        )
        return root.toString() to summary
    }

    private suspend fun applyPlainBackupJson(
        database: AppDatabase,
        profileStore: BusinessProfileStore,
        plainJson: String
    ): BackupSummary {
        val root = JSONObject(plainJson)
        val clients = root.optJSONArray("clients")?.let { parseClients(it) } ?: emptyList()
        val invoices = root.optJSONArray("invoices")?.let { parseInvoices(it) } ?: emptyList()
        val subscriptions = root.optJSONArray("subscriptions")?.let { parseSubscriptions(it) } ?: emptyList()
        val payments = root.optJSONArray("payments")?.let { parsePayments(it) } ?: emptyList()
        val payouts = root.optJSONArray("payouts")?.let { parsePayouts(it) } ?: emptyList()
        val expenses = root.optJSONArray("expenses")?.let { parseExpenses(it) } ?: emptyList()
        val orders = root.optJSONArray("orders")?.let { parseOrders(it) } ?: emptyList()
        val tradingWallets = root.optJSONArray("tradingWallets")?.let { parseWallets(it) } ?: emptyList()
        val botConfig = root.optJSONObject("botConfig")?.let { parseBotConfig(it) }
        val botOrders = root.optJSONArray("botOrders")?.let { parseBotOrders(it) } ?: emptyList()
        val botPositions = root.optJSONArray("botPositions")?.let { parseBotPositions(it) } ?: emptyList()

        database.withTransaction {
            if (clients.isNotEmpty()) database.clientDao().insertClients(clients)
            if (invoices.isNotEmpty()) database.invoiceDao().insertInvoices(invoices)
            if (subscriptions.isNotEmpty()) database.subscriptionDao().insertSubscriptions(subscriptions)
            if (payments.isNotEmpty()) database.paymentDao().insertPayments(payments)
            if (payouts.isNotEmpty()) {
                database.payoutDao().insertPayouts(
                    payouts.map { it.copy(destinationIban = SecureFieldCipher.encrypt(it.destinationIban)) }
                )
            }
            if (expenses.isNotEmpty()) database.expenseDao().insertExpenses(expenses)
            if (orders.isNotEmpty()) database.orderDao().insertOrders(orders)
            tradingWallets.forEach { database.walletDao().upsertWallet(it) }
            botConfig?.let { database.botConfigDao().upsertConfig(it) }
            if (botOrders.isNotEmpty()) database.botOrderDao().insertOrders(botOrders)
            if (botPositions.isNotEmpty()) database.botPositionDao().insertPositions(botPositions)
        }

        root.optJSONObject("businessProfile")?.let { obj ->
            val current = profileStore.load()
            profileStore.save(parseProfile(obj, current.logoPath))
        }

        return BackupSummary(
            clientsCount = clients.size,
            invoicesCount = invoices.size,
            expensesCount = expenses.size,
            subscriptionsCount = subscriptions.size,
            paymentsCount = payments.size,
            payoutsCount = payouts.size,
            ordersCount = orders.size,
            tradingWalletsCount = tradingWallets.size,
            botOrdersCount = botOrders.size,
            botPositionsCount = botPositions.size
        )
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    private fun serializeProfile(p: BusinessProfile) = JSONObject().apply {
        put("billingOwnerName", p.billingOwnerName)
        put("billingOwnerEmail", p.billingOwnerEmail)
        put("legalName", p.legalName)
        put("vatNumber", p.vatNumber)
        put("kvkNumber", p.kvkNumber)
        put("businessAddress", p.businessAddress)
        put("currency", p.currency)
        put("defaultTermsDays", p.defaultTermsDays)
        put("bankName", p.bankName)
        put("ibanNumber", p.formattedIban)
        put("bicCode", p.normalizedBic)
        put("defaultVatRate", p.defaultVatRate)
        put("autoEmailReceipts", p.autoEmailReceipts)
        put("biometricLock", p.biometricLock)
        put("isDarkTheme", p.isDarkTheme)
        put("appLanguage", p.appLanguage)
        put("spatialEnabled", p.spatialEnabled)
        put("spatialIntensity", p.spatialIntensity.toDouble())
        put("spatialAmbientGrid", p.spatialAmbientGrid)
        put("livePayoutMode", p.livePayoutMode)
    }

    private fun parseProfile(o: JSONObject, existingLogoPath: String) = BusinessProfile(
        billingOwnerName = o.optString("billingOwnerName", BusinessProfile.DEFAULT_OWNER_NAME),
        billingOwnerEmail = o.optString("billingOwnerEmail", BusinessProfile.DEFAULT_OWNER_EMAIL),
        legalName = o.optString("legalName", BusinessProfile.DEFAULT_LEGAL_NAME),
        vatNumber = o.optString("vatNumber", BusinessProfile.DEFAULT_VAT_NUMBER),
        kvkNumber = o.optString("kvkNumber", BusinessProfile.DEFAULT_KVK_NUMBER),
        businessAddress = o.optString("businessAddress", BusinessProfile.DEFAULT_ADDRESS),
        currency = o.optString("currency", BusinessProfile.DEFAULT_CURRENCY),
        defaultTermsDays = o.optInt("defaultTermsDays", BusinessProfile.DEFAULT_TERMS_DAYS),
        bankName = o.optString("bankName", BusinessProfile.DEFAULT_BANK_NAME),
        ibanNumber = o.optString("ibanNumber", BusinessProfile.DEFAULT_IBAN),
        bicCode = o.optString("bicCode", BusinessProfile.DEFAULT_BIC),
        defaultVatRate = o.optDouble("defaultVatRate", BusinessProfile.DEFAULT_VAT_RATE),
        autoEmailReceipts = o.optBoolean("autoEmailReceipts", true),
        biometricLock = o.optBoolean("biometricLock", false),
        isDarkTheme = o.optBoolean("isDarkTheme", false),
        appLanguage = o.optString("appLanguage", BusinessProfile.DEFAULT_APP_LANGUAGE),
        spatialEnabled = o.optBoolean("spatialEnabled", true),
        spatialIntensity = o.optDouble("spatialIntensity", BusinessProfile.DEFAULT_SPATIAL_INTENSITY.toDouble()).toFloat(),
        spatialAmbientGrid = o.optBoolean("spatialAmbientGrid", true),
        logoPath = existingLogoPath,
        livePayoutMode = o.optBoolean("livePayoutMode", false)
    )

    private fun serializeClient(c: ClientEntity) = JSONObject().apply {
        put("id", c.id); put("name", c.name); put("contactPerson", c.contactPerson)
        put("email", c.email); put("phone", c.phone); put("taxNumber", c.taxNumber)
        put("address", c.address); put("country", c.country); put("currency", c.currency)
        put("paymentTermsDays", c.paymentTermsDays); put("notes", c.notes); put("createdAt", c.createdAt)
    }

    private fun parseClients(arr: JSONArray) = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        ClientEntity(
            id = o.getString("id"), name = o.optString("name", ""),
            contactPerson = o.optString("contactPerson", ""), email = o.optString("email", ""),
            phone = o.optString("phone", ""), taxNumber = o.optString("taxNumber", ""),
            address = o.optString("address", ""), country = o.optString("country", "Netherlands"),
            currency = o.optString("currency", "EUR"), paymentTermsDays = o.optInt("paymentTermsDays", 14),
            notes = o.optString("notes", ""), createdAt = o.optLong("createdAt", System.currentTimeMillis())
        )
    }

    private fun serializeInvoice(v: InvoiceEntity) = JSONObject().apply {
        put("id", v.id); put("clientId", v.clientId); put("clientName", v.clientName)
        put("clientEmail", v.clientEmail); put("status", v.status); put("issueDate", v.issueDate)
        put("dueDate", v.dueDate); put("currency", v.currency); put("itemsJson", v.itemsJson)
        put("subtotal", v.subtotal); put("taxTotal", v.taxTotal); put("discountTotal", v.discountTotal)
        put("totalAmount", v.totalAmount); put("amountPaid", v.amountPaid); put("paymentTerms", v.paymentTerms)
        put("notes", v.notes); if (v.paidAt != null) put("paidAt", v.paidAt); put("createdAt", v.createdAt)
    }

    private fun parseInvoices(arr: JSONArray) = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        InvoiceEntity(
            id = o.getString("id"), clientId = o.optString("clientId", ""),
            clientName = o.optString("clientName", ""), clientEmail = o.optString("clientEmail", ""),
            status = o.optString("status", "PENDING"), issueDate = o.optLong("issueDate", 0L),
            dueDate = o.optLong("dueDate", 0L), currency = o.optString("currency", "EUR"),
            itemsJson = o.optString("itemsJson", "[]"), subtotal = o.optDouble("subtotal", 0.0),
            taxTotal = o.optDouble("taxTotal", 0.0), discountTotal = o.optDouble("discountTotal", 0.0),
            totalAmount = o.optDouble("totalAmount", 0.0), amountPaid = o.optDouble("amountPaid", 0.0),
            paymentTerms = o.optString("paymentTerms", "Net 14 Days"), notes = o.optString("notes", ""),
            paidAt = if (o.has("paidAt") && !o.isNull("paidAt")) o.getLong("paidAt") else null,
            createdAt = o.optLong("createdAt", System.currentTimeMillis())
        )
    }

    private fun serializeSubscription(s: SubscriptionEntity) = JSONObject().apply {
        put("id", s.id); put("clientId", s.clientId); put("clientName", s.clientName)
        put("planName", s.planName); put("amount", s.amount); put("currency", s.currency)
        put("interval", s.interval); put("status", s.status); put("nextBillingDate", s.nextBillingDate)
        put("notes", s.notes); put("createdAt", s.createdAt)
    }

    private fun parseSubscriptions(arr: JSONArray) = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        SubscriptionEntity(
            id = o.getString("id"), clientId = o.optString("clientId", ""),
            clientName = o.optString("clientName", ""), planName = o.optString("planName", ""),
            amount = o.optDouble("amount", 0.0), currency = o.optString("currency", "EUR"),
            interval = o.optString("interval", "MONTHLY"), status = o.optString("status", "ACTIVE"),
            nextBillingDate = o.optLong("nextBillingDate", 0L), notes = o.optString("notes", ""),
            createdAt = o.optLong("createdAt", System.currentTimeMillis())
        )
    }

    private fun serializePayment(p: PaymentEntity) = JSONObject().apply {
        put("id", p.id); put("invoiceId", p.invoiceId); put("clientName", p.clientName)
        put("amount", p.amount); put("currency", p.currency); put("paymentMethod", p.paymentMethod)
        put("transactionRef", p.transactionRef); put("paymentDate", p.paymentDate); put("notes", p.notes)
    }

    private fun parsePayments(arr: JSONArray) = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        PaymentEntity(
            id = o.getString("id"), invoiceId = o.optString("invoiceId", ""),
            clientName = o.optString("clientName", ""), amount = o.optDouble("amount", 0.0),
            currency = o.optString("currency", "EUR"), paymentMethod = o.optString("paymentMethod", ""),
            transactionRef = o.optString("transactionRef", ""), paymentDate = o.optLong("paymentDate", 0L),
            notes = o.optString("notes", "")
        )
    }

    private fun serializePayout(p: PayoutEntity) = JSONObject().apply {
        put("id", p.id); put("ownerId", p.ownerId); put("ownerName", p.ownerName)
        put("amount", p.amount); put("currency", p.currency); put("fee", p.fee)
        put("netAmount", p.netAmount); put("status", p.status); put("destinationBank", p.destinationBank)
        put("destinationIban", p.destinationIban); put("destinationBic", p.destinationBic)
        put("payoutSpeed", p.payoutSpeed); put("reference", p.reference)
        put("initiatedAt", p.initiatedAt); put("estimatedArrivalAt", p.estimatedArrivalAt)
        if (p.completedAt != null) put("completedAt", p.completedAt)
        put("notes", p.notes); put("providerRail", p.providerRail)
        p.stripePayoutId?.let { put("stripePayoutId", it) }
        p.stripeBalanceTxId?.let { put("stripeBalanceTxId", it) }
        p.stripeArrivalDate?.let { put("stripeArrivalDate", it) }
        p.stripeDestinationBankId?.let { put("stripeDestinationBankId", it) }
        p.ingTransactionId?.let { put("ingTransactionId", it) }
    }

    private fun parsePayouts(arr: JSONArray) = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        PayoutEntity(
            id = o.getString("id"), ownerId = o.optString("ownerId", "jurgen-westerveld"),
            ownerName = o.optString("ownerName", ""), amount = o.optDouble("amount", 0.0),
            currency = o.optString("currency", "EUR"), fee = o.optDouble("fee", 0.0),
            netAmount = o.optDouble("netAmount", 0.0), status = o.optString("status", "COMPLETED"),
            destinationBank = o.optString("destinationBank", ""), destinationIban = o.optString("destinationIban", ""),
            destinationBic = o.optString("destinationBic", ""), payoutSpeed = o.optString("payoutSpeed", "STRIPE_INSTANT"),
            reference = o.optString("reference", ""), initiatedAt = o.optLong("initiatedAt", 0L),
            estimatedArrivalAt = o.optLong("estimatedArrivalAt", 0L),
            completedAt = if (o.has("completedAt") && !o.isNull("completedAt")) o.getLong("completedAt") else null,
            notes = o.optString("notes", ""),
            stripePayoutId = o.optString("stripePayoutId").ifBlank { null },
            stripeBalanceTxId = o.optString("stripeBalanceTxId").ifBlank { null },
            stripeArrivalDate = if (o.has("stripeArrivalDate") && !o.isNull("stripeArrivalDate")) o.getLong("stripeArrivalDate") else null,
            stripeDestinationBankId = o.optString("stripeDestinationBankId").ifBlank { null },
            ingTransactionId = o.optString("ingTransactionId").ifBlank { null },
            providerRail = o.optString("providerRail", "STRIPE")
        )
    }

    private fun serializeExpense(e: ExpenseEntity) = JSONObject().apply {
        put("id", e.id); put("vendorName", e.vendorName); put("category", e.category)
        put("description", e.description); put("netAmount", e.netAmount); put("vatRate", e.vatRate)
        put("vatAmount", e.vatAmount); put("grossAmount", e.grossAmount); put("currency", e.currency)
        put("expenseDate", e.expenseDate); put("receiptRef", e.receiptRef)
        put("receiptImagePath", e.receiptImagePath)
        put("notes", e.notes); put("createdAt", e.createdAt)
    }

    private fun parseExpenses(arr: JSONArray) = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        ExpenseEntity(
            id = o.getString("id"), vendorName = o.optString("vendorName", ""),
            category = o.optString("category", "OTHER"), description = o.optString("description", ""),
            netAmount = o.optDouble("netAmount", 0.0), vatRate = o.optDouble("vatRate", 21.0),
            vatAmount = o.optDouble("vatAmount", 0.0), grossAmount = o.optDouble("grossAmount", 0.0),
            currency = o.optString("currency", "EUR"), expenseDate = o.optLong("expenseDate", 0L),
            receiptRef = o.optString("receiptRef", ""),
            receiptImagePath = o.optString("receiptImagePath", ""),
            notes = o.optString("notes", ""),
            createdAt = o.optLong("createdAt", System.currentTimeMillis())
        )
    }

    private fun serializeOrder(o: Order) = JSONObject().apply {
        put("id", o.id); put("clientID", o.clientID)
        put("productIDs", JSONArray(o.productIDs))
        put("amount", o.amount); put("status", o.status); put("timestamp", o.timestamp)
        o.invoiceId?.let { put("invoiceId", it) }
        put("shippingAddress", o.shippingAddress); put("customerEmail", o.customerEmail)
        put("customerName", o.customerName)
    }

    private fun parseOrders(arr: JSONArray) = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        val pidArr = o.optJSONArray("productIDs")
        val pids = if (pidArr != null) (0 until pidArr.length()).map { pidArr.getString(it) } else emptyList()
        Order(
            id = o.getString("id"), clientID = o.optString("clientID", ""),
            productIDs = pids, amount = o.optDouble("amount", 0.0),
            status = o.optString("status", "PENDING"), timestamp = o.optLong("timestamp", 0L),
            invoiceId = o.optString("invoiceId").ifBlank { null },
            shippingAddress = o.optString("shippingAddress", ""),
            customerEmail = o.optString("customerEmail", ""),
            customerName = o.optString("customerName", "")
        )
    }

    private fun serializeWallet(w: WalletEntity) = JSONObject().apply {
        put("id", w.id); put("mode", w.mode); put("currency", w.currency)
        put("availableBalance", w.availableBalance); put("lockedBalance", w.lockedBalance)
        put("updatedAt", w.updatedAt)
    }

    private fun parseWallets(arr: JSONArray) = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        WalletEntity(
            id = o.getString("id"),
            mode = o.optString("mode", "PAPER"),
            currency = o.optString("currency", "EUR"),
            availableBalance = o.optDouble("availableBalance", 0.0),
            lockedBalance = o.optDouble("lockedBalance", 0.0),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
        )
    }

    private fun serializeBotConfig(c: BotConfigEntity) = JSONObject().apply {
        put("id", c.id); put("enabled", c.enabled); put("killSwitch", c.killSwitch)
        put("symbol", c.symbol); put("maxOrderAmount", c.maxOrderAmount)
        put("maxDailyLoss", c.maxDailyLoss); put("minConfidence", c.minConfidence)
        put("activeMode", c.activeMode); put("targetCurrency", c.targetCurrency)
        put("kycStatus", c.kycStatus); put("signalAlertsEnabled", c.signalAlertsEnabled)
        put("kycLegalName", c.kycLegalName); put("kycCountryCode", c.kycCountryCode)
        put("kycDocType", c.kycDocType); put("kycRefId", c.kycRefId)
        put("kycSubmittedAt", c.kycSubmittedAt)
        put("strategyPreset", c.strategyPreset)
        put("stopLossPercent", c.stopLossPercent)
        put("takeProfitPercent", c.takeProfitPercent)
        put("updatedAt", c.updatedAt)
    }

    private fun parseBotConfig(o: JSONObject) = BotConfigEntity(
        id = o.optString("id", "default"),
        enabled = o.optBoolean("enabled", false),
        killSwitch = o.optBoolean("killSwitch", false),
        symbol = o.optString("symbol", "BTC/USDT"),
        maxOrderAmount = o.optDouble("maxOrderAmount", 100.0),
        maxDailyLoss = o.optDouble("maxDailyLoss", 250.0),
        minConfidence = o.optDouble("minConfidence", 0.72),
        activeMode = o.optString("activeMode", "PAPER"),
        targetCurrency = o.optString("targetCurrency", "EUR"),
        kycStatus = o.optString("kycStatus", "UNVERIFIED"),
        signalAlertsEnabled = o.optBoolean("signalAlertsEnabled", false),
        kycLegalName = o.optString("kycLegalName", ""),
        kycCountryCode = o.optString("kycCountryCode", "NL"),
        kycDocType = o.optString("kycDocType", "Passport"),
        kycRefId = o.optString("kycRefId", ""),
        kycSubmittedAt = o.optLong("kycSubmittedAt", 0L),
        strategyPreset = o.optString("strategyPreset", "BALANCED"),
        stopLossPercent = o.optDouble("stopLossPercent", 2.5),
        takeProfitPercent = o.optDouble("takeProfitPercent", 5.0),
        updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
    )

    private fun serializeBotOrder(b: BotOrderEntity) = JSONObject().apply {
        put("id", b.id); put("mode", b.mode); put("symbol", b.symbol); put("side", b.side)
        put("qty", b.qty); put("price", b.price); put("notionalAmount", b.notionalAmount)
        put("status", b.status); put("signalConfidence", b.signalConfidence)
        put("brokerOrderId", b.brokerOrderId); put("realizedPnl", b.realizedPnl)
        put("createdAt", b.createdAt)
    }

    private fun parseBotOrders(arr: JSONArray) = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        BotOrderEntity(
            id = o.getString("id"),
            mode = o.optString("mode", "PAPER"),
            symbol = o.optString("symbol", "BTC/USDT"),
            side = o.optString("side", "BUY"),
            qty = o.optDouble("qty", 0.0),
            price = o.optDouble("price", 0.0),
            notionalAmount = o.optDouble("notionalAmount", 0.0),
            status = o.optString("status", "FILLED"),
            signalConfidence = o.optDouble("signalConfidence", 0.0),
            brokerOrderId = o.optString("brokerOrderId", ""),
            realizedPnl = o.optDouble("realizedPnl", 0.0),
            createdAt = o.optLong("createdAt", System.currentTimeMillis())
        )
    }

    private fun serializeBotPosition(p: BotPositionEntity) = JSONObject().apply {
        put("id", p.id); put("mode", p.mode); put("symbol", p.symbol); put("side", p.side)
        put("qty", p.qty); put("entryPrice", p.entryPrice); put("notionalAmount", p.notionalAmount)
        put("quoteCurrency", p.quoteCurrency); put("status", p.status)
        p.exitPrice?.let { put("exitPrice", it) }
        put("realizedPnl", p.realizedPnl); put("openedAt", p.openedAt)
        p.closedAt?.let { put("closedAt", it) }
        p.stopLossPrice?.let { put("stopLossPrice", it) }
        p.takeProfitPrice?.let { put("takeProfitPrice", it) }
    }

    private fun parseBotPositions(arr: JSONArray) = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        BotPositionEntity(
            id = o.getString("id"),
            mode = o.optString("mode", "PAPER"),
            symbol = o.optString("symbol", "BTC/USDT"),
            side = o.optString("side", "BUY"),
            qty = o.optDouble("qty", 0.0),
            entryPrice = o.optDouble("entryPrice", 0.0),
            notionalAmount = o.optDouble("notionalAmount", 0.0),
            quoteCurrency = o.optString("quoteCurrency", "USDC"),
            status = o.optString("status", "OPEN"),
            exitPrice = if (o.has("exitPrice") && !o.isNull("exitPrice")) o.getDouble("exitPrice") else null,
            realizedPnl = o.optDouble("realizedPnl", 0.0),
            openedAt = o.optLong("openedAt", System.currentTimeMillis()),
            closedAt = if (o.has("closedAt") && !o.isNull("closedAt")) o.getLong("closedAt") else null,
            stopLossPrice = if (o.has("stopLossPrice") && !o.isNull("stopLossPrice")) o.getDouble("stopLossPrice") else null,
            takeProfitPrice = if (o.has("takeProfitPrice") && !o.isNull("takeProfitPrice")) o.getDouble("takeProfitPrice") else null
        )
    }
}

