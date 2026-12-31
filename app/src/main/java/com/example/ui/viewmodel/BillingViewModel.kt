package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.local.PayoutSpeed
import com.example.data.local.PayoutStatus
import com.example.data.local.SubscriptionEntity
import com.example.data.local.WalletEntity
import com.example.util.BackupSummary
import com.example.util.LocalBackupManager
import com.example.util.NeuralSignalAlertScheduler
import com.example.data.model.BillingInterval
import com.example.data.model.BusinessProfile
import com.example.data.model.ClientActivityItem
import com.example.data.model.ClientActivityType
import com.example.data.model.InvoiceItem
import com.example.data.model.InvoiceItemSerializer
import com.example.data.model.InvoiceStatus
import com.example.data.model.Cart
import com.example.data.model.CartItem
import com.example.data.model.ContainmentPolicy
import com.example.data.model.ContainmentStatus
import com.example.data.model.FirewallRuleStatus
import com.example.data.model.Order
import com.example.data.model.OrderItem
import com.example.data.model.Product
import com.example.data.model.SecurityAuditEventType
import com.example.data.model.SecurityAuditLogEntry
import com.example.data.security.TransactionRiskGuard
import com.example.data.model.SecurityBaselineDefaults
import com.example.data.model.SecurityPostureMetrics
import com.example.data.model.SecurityThreatEvent
import com.example.data.model.ThreatSeverity
import com.example.data.repository.BillingRepository
import com.example.data.repository.CommerceRepository
import com.example.data.repository.OrderRepository
import com.example.data.service.AiBillingCommunicationService
import com.example.data.service.AutoPayoutRules
import com.example.data.service.BotRiskEvaluator
import com.example.data.service.IngBankHelpers
import com.example.data.service.IngLiveAccountState
import com.example.data.service.InvoiceCommunicationRequest
import com.example.data.service.InvoiceCommunicationResult
import com.example.data.service.InvoiceCommunicationTone
import com.example.data.service.KycOnboardingService
import com.example.data.service.KycState
import com.example.data.service.KycSubmissionRequest
import com.example.data.service.LiveExchangeOrderAdapter
import com.example.data.service.LiveReadinessSnapshot
import com.example.data.service.LocalNeuralSignalService
import com.example.data.service.MarketDataFeedService
import com.example.data.service.MarketPricesSnapshot
import com.example.data.service.NeuralMarketPair
import com.example.data.service.NeuralPnlCalculator
import com.example.data.service.NeuralPnlSummary
import com.example.data.service.PayoutGatewayStatus
import com.example.data.service.RiskTargetsCalculator
import com.example.data.service.StrategyPreset
import com.example.data.service.PayoutLiveService
import com.example.data.service.PayoutModeReadiness
import com.example.data.service.SecurityDefenseService
import com.example.data.service.SettlementWebhookEvent
import com.example.data.service.StripeLiveBalanceState
import com.example.data.service.StripePublishableConfigState
import com.example.data.service.TradingMode
import com.example.data.service.WiseCorridor
import com.example.data.service.WiseGlobalPayoutAdapter
import com.google.firebase.auth.FirebaseAuth
import com.oistars.billings.BuildConfig
import kotlinx.coroutines.tasks.await
import com.stripe.android.PaymentConfiguration
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FinancialMetrics(
    val totalInvoiced: Double = 0.0,
    val totalPaid: Double = 0.0,
    val totalOutstanding: Double = 0.0,
    val totalOverdue: Double = 0.0,
    val totalDrafts: Double = 0.0,
    val totalQuotes: Double = 0.0,
    val totalInvoicesCount: Int = 0,
    val paidInvoicesCount: Int = 0,
    val pendingInvoicesCount: Int = 0,
    val overdueInvoicesCount: Int = 0,
    val draftInvoicesCount: Int = 0,
    val quotesCount: Int = 0,
    val monthlyRecurringRevenue: Double = 0.0,
    val activeSubscriptionsCount: Int = 0,
    val collectionRatePercent: Int = 0
)

data class OwnerPayoutMetrics(
    val availableBalance: Double = 0.0,
    val pendingPayoutsAmount: Double = 0.0,
    val totalPaidOutLifetime: Double = 0.0,
    val totalPayoutsCount: Int = 0,
    val completedPayoutsCount: Int = 0,
    val inTransitPayoutsCount: Int = 0,
    val lastPayoutDate: Long? = null,
    val lastPayoutAmount: Double? = null,
    val currency: String = "EUR",
    val clearedFundsBalance: Double = 0.0,
    val pendingFundsBalance: Double = 0.0,
    val grossRevenueTotal: Double = 0.0,
    val clearedOrdersAmount: Double = 0.0,
    val clearedOrdersCount: Int = 0,
    val pendingOrdersAmount: Double = 0.0,
    val pendingOrdersCount: Int = 0,
    val clearedInvoicesAmount: Double = 0.0,
    val pendingInvoicesAmount: Double = 0.0,
    val clearanceRatePercent: Int = 100
)

sealed interface StripePaymentTarget {
    data class CartOrder(
        val customerName: String,
        val customerEmail: String,
        val shippingAddress: String,
        val amountEur: Double
    ) : StripePaymentTarget

    data class InvoicePayment(
        val invoice: InvoiceEntity,
        val amountDue: Double
    ) : StripePaymentTarget
}

data class ActiveStripePaymentSession(
    val paymentIntentId: String,
    val clientSecret: String,
    val publishableKey: String,
    val customerName: String,
    val customerEmail: String,
    val amount: Double,
    val currency: String,
    val isLiveMode: Boolean,
    val target: StripePaymentTarget
)

class BillingViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getDatabase(application, viewModelScope)
    private val repository = BillingRepository(database)
    private val commerceRepository = CommerceRepository(application)
    val orderRepository = OrderRepository(database.orderDao(), application)
    val aiBillingService = AiBillingCommunicationService(application)
    private val securityDefenseService = SecurityDefenseService(application)
    private val businessProfileStore = BusinessProfileStore(application)

    private val _businessProfile = MutableStateFlow(businessProfileStore.load())
    val businessProfile: StateFlow<BusinessProfile> = _businessProfile.asStateFlow()

    private val payoutLiveService = PayoutLiveService(
        context = application,
        destinationProvider = { _businessProfile.value }
    )

    fun saveBusinessProfile(profile: BusinessProfile): BusinessProfile {
        val persisted = businessProfileStore.save(profile)
        _businessProfile.value = persisted
        payoutLiveService.syncDestinationFromProfile(persisted)
        _userFeedbackMessage.value = "Business & payout settings saved and synced."
        return persisted
    }

    fun saveStripePayoutDestination(
        ownerEmail: String,
        companyName: String,
        country: String,
        iban: String,
        bankName: String,
        currency: String
    ): BusinessProfile {
        val current = _businessProfile.value
        val updated = current.copy(
            stripeOwnerEmail = ownerEmail.trim().ifBlank { BusinessProfile.DEFAULT_STRIPE_OWNER_EMAIL },
            stripeCompanyName = companyName.trim().ifBlank { BusinessProfile.DEFAULT_STRIPE_COMPANY_NAME },
            stripePayoutCountry = country.trim().uppercase().ifBlank { BusinessProfile.DEFAULT_STRIPE_COUNTRY },
            ibanNumber = iban.trim().ifBlank { current.ibanNumber },
            bankName = bankName.trim().ifBlank { current.bankName },
            currency = BusinessProfile.parseCurrencyCode(currency.ifBlank { current.currency }),
            stripeConnectionRemoved = false
        )
        val persisted = businessProfileStore.save(updated)
        _businessProfile.value = persisted
        payoutLiveService.syncDestinationFromProfile(persisted)
        _userFeedbackMessage.value = "Stripe payout destination saved for ${persisted.stripeOwnerEmail}."
        return persisted
    }

    fun removeOldStripeConnection(
        nextOwnerEmail: String = BusinessProfile.DEFAULT_STRIPE_OWNER_EMAIL,
        onComplete: ((String) -> Unit)? = null
    ) {
        val cleanEmail = nextOwnerEmail.trim().ifBlank { BusinessProfile.DEFAULT_STRIPE_OWNER_EMAIL }
        val updated = _businessProfile.value.copy(
            stripeAccountId = "",
            stripeOwnerEmail = cleanEmail,
            stripeConnectionRemoved = true
        )
        val persisted = businessProfileStore.save(updated)
        _businessProfile.value = persisted
        payoutLiveService.resetStripeConnectionLocally(cleanEmail)
        viewModelScope.launch {
            payoutLiveService.disconnectStripeConnection(cleanEmail)
            val msg = "Old Stripe connection removed. Ready to connect $cleanEmail."
            _userFeedbackMessage.value = msg
            onComplete?.invoke(msg)
        }
    }

    fun startStripeOnboarding(
        ownerEmail: String,
        companyName: String,
        country: String,
        onOpenUrl: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val saved = saveStripePayoutDestination(
                ownerEmail = ownerEmail,
                companyName = companyName,
                country = country,
                iban = _businessProfile.value.ibanNumber,
                bankName = _businessProfile.value.bankName,
                currency = _businessProfile.value.currency
            )
            payoutLiveService.createStripeOnboardingLink(
                ownerEmail = saved.stripeOwnerEmail,
                companyName = saved.stripeCompanyName,
                country = saved.stripePayoutCountry
            ).onSuccess { result ->
                val updated = businessProfileStore.save(
                    _businessProfile.value.copy(
                        stripeAccountId = result.accountId,
                        stripeOwnerEmail = result.ownerEmail,
                        stripeCompanyName = result.companyName,
                        stripePayoutCountry = result.country,
                        stripeConnectionRemoved = false
                    )
                )
                _businessProfile.value = updated
                payoutLiveService.syncDestinationFromProfile(updated)
                onOpenUrl(result.url)
            }.onFailure { err ->
                onError(err.message ?: "Unable to start Stripe onboarding. Check backend configuration.")
            }
        }
    }

    fun saveStripeBankIban(
        iban: String,
        currency: String,
        country: String,
        accountHolderName: String,
        accountHolderType: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            saveStripePayoutDestination(
                ownerEmail = _businessProfile.value.stripeOwnerEmail,
                companyName = accountHolderName.ifBlank { _businessProfile.value.stripeCompanyName },
                country = country,
                iban = iban,
                bankName = _businessProfile.value.bankName,
                currency = currency
            )
            payoutLiveService.saveStripePayoutIban(
                iban = iban,
                currency = currency,
                country = country,
                accountHolderName = accountHolderName,
                accountHolderType = accountHolderType
            ).onSuccess { result ->
                onSuccess("Bank account saved (•••• ${result.last4} · ${result.currency}).")
            }.onFailure { err ->
                onError(err.message ?: "Saved locally. Connect Stripe backend to attach IBAN remotely.")
            }
        }
    }

    fun openStripeExpressDashboard(
        onOpenUrl: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            payoutLiveService.createStripeDashboardLink()
                .onSuccess(onOpenUrl)
                .onFailure { err ->
                    onError(err.message ?: "Unable to open Stripe Express Dashboard.")
                }
        }
    }

    fun setDarkThemePreference(enabled: Boolean) {
        businessProfileStore.setDarkTheme(enabled)
        _businessProfile.value = _businessProfile.value.copy(isDarkTheme = enabled)
    }

    fun setBiometricLockPreference(enabled: Boolean) {
        businessProfileStore.setBiometricLock(enabled)
        _businessProfile.value = _businessProfile.value.copy(biometricLock = enabled)
    }

    fun setAutoEmailReceiptsPreference(enabled: Boolean) {
        businessProfileStore.setAutoEmailReceipts(enabled)
        _businessProfile.value = _businessProfile.value.copy(autoEmailReceipts = enabled)
    }

    fun setAppLanguagePreference(languageCode: String) {
        val safeCode = languageCode.takeIf { it in BusinessProfile.SUPPORTED_LANGUAGES }
            ?: BusinessProfile.DEFAULT_APP_LANGUAGE
        businessProfileStore.setAppLanguage(safeCode)
        _businessProfile.value = _businessProfile.value.copy(appLanguage = safeCode)
    }

    fun setSpatialEnabledPreference(enabled: Boolean) {
        businessProfileStore.setSpatialEnabled(enabled)
        _businessProfile.value = _businessProfile.value.copy(spatialEnabled = enabled)
    }

    fun setSpatialIntensityPreference(intensity: Float) {
        val safe = intensity.coerceIn(0.2f, 1.0f)
        businessProfileStore.setSpatialIntensity(safe)
        _businessProfile.value = _businessProfile.value.copy(spatialIntensity = safe)
    }

    fun setSpatialAmbientGridPreference(enabled: Boolean) {
        businessProfileStore.setSpatialAmbientGrid(enabled)
        _businessProfile.value = _businessProfile.value.copy(spatialAmbientGrid = enabled)
    }

    fun setBusinessLogoPath(path: String) {
        businessProfileStore.setLogoPath(path)
        _businessProfile.value = _businessProfile.value.copy(logoPath = path)
    }

    fun setLivePayoutMode(enabled: Boolean) {
        businessProfileStore.setLivePayoutMode(enabled)
        _businessProfile.value = _businessProfile.value.copy(livePayoutMode = enabled)
        _userFeedbackMessage.value = if (enabled) {
            if (payoutModeReadiness.value.canDispatchLive) {
                "Live Payout Mode enabled — transfers route to live bank rails."
            } else {
                "Live Payout Mode enabled — complete readiness checks before sending real payouts."
            }
        } else {
            "Ledger Mode enabled — payouts are recorded locally only."
        }
    }

    fun exportEncryptedBackup(
        destinationUri: android.net.Uri,
        passphrase: String,
        onComplete: (Result<BackupSummary>) -> Unit
    ) {
        viewModelScope.launch {
            val result = LocalBackupManager.exportEncryptedBackup(
                context = getApplication(),
                database = database,
                profileStore = businessProfileStore,
                destinationUri = destinationUri,
                passphrase = passphrase
            )
            onComplete(result)
        }
    }

    fun restoreEncryptedBackup(
        sourceUri: android.net.Uri,
        passphrase: String,
        onComplete: (Result<BackupSummary>) -> Unit
    ) {
        viewModelScope.launch {
            val result = LocalBackupManager.restoreEncryptedBackup(
                context = getApplication(),
                database = database,
                profileStore = businessProfileStore,
                sourceUri = sourceUri,
                passphrase = passphrase
            )
            if (result.isSuccess) {
                _businessProfile.value = businessProfileStore.load()
            }
            onComplete(result)
        }
    }

    private fun authenticatedUidOrNull(): String? =
        FirebaseAuth.getInstance().currentUser?.uid?.takeIf { it.isNotBlank() }

    private fun activeUserId(): String =
        authenticatedUidOrNull() ?: "jurgen-westerveld"

    private val _isGeneratingAiCommunication = MutableStateFlow(false)
    val isGeneratingAiCommunication: StateFlow<Boolean> = _isGeneratingAiCommunication.asStateFlow()

    private val _lastGeneratedAiCommunication = MutableStateFlow<InvoiceCommunicationResult?>(null)
    val lastGeneratedAiCommunication: StateFlow<InvoiceCommunicationResult?> = _lastGeneratedAiCommunication.asStateFlow()

    // Live Payout Gateway, Stripe Connect, ING Open Banking & Settlement Streams
    val payoutGatewayStatus: StateFlow<PayoutGatewayStatus> = payoutLiveService.gatewayStatus
    val stripeBalanceState: StateFlow<StripeLiveBalanceState> = payoutLiveService.stripeBalanceState
    val stripePublishableState: StateFlow<StripePublishableConfigState> = payoutLiveService.stripePublishableState
    val ingAccountState: StateFlow<IngLiveAccountState> = payoutLiveService.ingAccountState

    val payoutModeReadiness: StateFlow<PayoutModeReadiness> = combine(
        businessProfile,
        stripeBalanceState,
        ingAccountState
    ) { profile, stripe, ing ->
        PayoutModeReadiness.evaluate(
            profile = profile,
            stripeState = stripe,
            ingState = ing,
            hasAuthSession = authenticatedUidOrNull() != null,
            stripePublishableKey = payoutLiveService.configuredPublishableKey()
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PayoutModeReadiness.evaluate(
            profile = _businessProfile.value,
            stripeState = payoutLiveService.stripeBalanceState.value,
            ingState = payoutLiveService.ingAccountState.value,
            hasAuthSession = authenticatedUidOrNull() != null,
            stripePublishableKey = payoutLiveService.configuredPublishableKey()
        )
    )

    // --- Neural Trading & Banking Bot State ---
    val tradingWallets: StateFlow<List<WalletEntity>> = repository.allTradingWallets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val botConfig: StateFlow<BotConfigEntity> = repository.botConfig
        .let { flow ->
            kotlinx.coroutines.flow.flow {
                flow.collect { emit(it ?: BotConfigEntity()) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BotConfigEntity())

    val botOrders: StateFlow<List<BotOrderEntity>> = repository.allBotOrders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val botPositions: StateFlow<List<BotPositionEntity>> = repository.allBotPositions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _marketPrices = MutableStateFlow(MarketPricesSnapshot())
    val marketPrices: StateFlow<MarketPricesSnapshot> = _marketPrices.asStateFlow()

    private val _isRefreshingMarketPrices = MutableStateFlow(false)
    val isRefreshingMarketPrices: StateFlow<Boolean> = _isRefreshingMarketPrices.asStateFlow()

    val neuralPnlSummary: StateFlow<NeuralPnlSummary> = combine(
        botConfig,
        botPositions,
        marketPrices
    ) { cfg, positions, prices ->
        NeuralPnlCalculator.summarize(
            mode = TradingMode.fromString(cfg.activeMode),
            positions = positions,
            marketPrices = prices
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), NeuralPnlSummary())

    val neuralLiveReadiness: StateFlow<LiveReadinessSnapshot> = combine(
        botConfig,
        businessProfile
    ) { cfg, profile ->
        LiveReadinessSnapshot(
            kycState = KycState.fromString(cfg.kycStatus),
            backendBaseUrl = BuildConfig.BACKEND_BASE_URL,
            authSessionReady = authenticatedUidOrNull() != null,
            livePayoutModeEnabled = profile.livePayoutMode
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        LiveReadinessSnapshot(
            kycState = KycState.UNVERIFIED,
            backendBaseUrl = BuildConfig.BACKEND_BASE_URL,
            authSessionReady = authenticatedUidOrNull() != null,
            livePayoutModeEnabled = _businessProfile.value.livePayoutMode
        )
    )

    private val _isRunningBotCycle = MutableStateFlow(false)
    val isRunningBotCycle: StateFlow<Boolean> = _isRunningBotCycle.asStateFlow()

    private val _botStatusMessage = MutableStateFlow<String?>(null)
    val botStatusMessage: StateFlow<String?> = _botStatusMessage.asStateFlow()

    private val _activeStripePaymentSession = MutableStateFlow<ActiveStripePaymentSession?>(null)
    val activeStripePaymentSession: StateFlow<ActiveStripePaymentSession?> = _activeStripePaymentSession.asStateFlow()

    private val _isProcessingStripeCheckout = MutableStateFlow(false)
    val isProcessingStripeCheckout: StateFlow<Boolean> = _isProcessingStripeCheckout.asStateFlow()

    private val _settlementWebhooks = MutableStateFlow<List<SettlementWebhookEvent>>(emptyList())
    val settlementWebhooks: StateFlow<List<SettlementWebhookEvent>> = _settlementWebhooks.asStateFlow()

    private val _autoPayoutRules = MutableStateFlow(AutoPayoutRules())
    val autoPayoutRules: StateFlow<AutoPayoutRules> = _autoPayoutRules.asStateFlow()

    private val _isPayoutSyncing = MutableStateFlow(false)
    val isPayoutSyncing: StateFlow<Boolean> = _isPayoutSyncing.asStateFlow()

    // Security Operations & Live Threat Defense Streams
    private val _securityThreats = MutableStateFlow(SecurityBaselineDefaults.initialThreats())
    val securityThreats: StateFlow<List<SecurityThreatEvent>> = _securityThreats.asStateFlow()

    val firewallRules: StateFlow<List<FirewallRuleStatus>> = securityDefenseService.firewallRules

    private val _securityAuditLogs = MutableStateFlow(SecurityBaselineDefaults.initialAuditLogs())
    val securityAuditLogs: StateFlow<List<SecurityAuditLogEntry>> = _securityAuditLogs.asStateFlow()

    private val _containmentPolicy = MutableStateFlow(ContainmentPolicy())
    val containmentPolicy: StateFlow<ContainmentPolicy> = _containmentPolicy.asStateFlow()

    private val _isScanningSecurity = MutableStateFlow(false)
    val isScanningSecurity: StateFlow<Boolean> = _isScanningSecurity.asStateFlow()

    val securityPostureMetrics: StateFlow<SecurityPostureMetrics> = combine(
        _securityThreats,
        firewallRules,
        securityDefenseService.lastScanTimestamp
    ) { threats, rules, scanAt ->
        val pendingApprovals = threats.count { it.containmentStatus == ContainmentStatus.PENDING_HUMAN_APPROVAL }
        val activeUncontained = threats.count {
            it.containmentStatus == ContainmentStatus.DETECTED ||
                it.containmentStatus == ContainmentStatus.AI_ASSESSED ||
                it.containmentStatus == ContainmentStatus.PENDING_HUMAN_APPROVAL
        }
        val autoContained = threats.count {
            it.containmentStatus == ContainmentStatus.AUTO_CONTAINED ||
                it.containmentStatus == ContainmentStatus.APPROVED_CONTAINED
        }
        val blockedTotal = rules.sumOf { it.blockedCount }
        val posture = (100 - (pendingApprovals * 8) - (activeUncontained * 4)).coerceIn(55, 99)
        SecurityPostureMetrics(
            postureScore = posture,
            activeThreatsCount = activeUncontained,
            firewallBreachesBlocked = blockedTotal,
            autoContainedCount = autoContained,
            pendingHumanApprovalsCount = pendingApprovals,
            lastScanAt = scanAt
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SecurityPostureMetrics())

    // E-Commerce Data Streams (Cloud Firestore when signed in, local default catalog otherwise)
    val allProducts: StateFlow<List<Product>> = (if (authenticatedUidOrNull() != null) {
        commerceRepository.observeProducts()
    } else {
        flowOf(Product.defaultCatalog())
    }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Product.defaultCatalog())

    private val _userCart = MutableStateFlow(Cart(userId = authenticatedUidOrNull() ?: ""))
    val userCart: StateFlow<Cart> = _userCart.asStateFlow()

    val userOrders: StateFlow<List<Order>> = orderRepository.allOrders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Real-time order change notification for UI feedback
    private val _realtimeOrderAlert = MutableStateFlow<String?>(null)
    val realtimeOrderAlert: StateFlow<String?> = _realtimeOrderAlert.asStateFlow()

    fun dismissOrderAlert() {
        _realtimeOrderAlert.value = null
    }

    fun updateOrderStatus(orderId: String, newStatus: String) {
        viewModelScope.launch {
            val uid = authenticatedUidOrNull() ?: _userCart.value.userId
            orderRepository.updateOrderStatus(orderId, newStatus, uid)
            _userFeedbackMessage.value = "Order #$orderId status updated to $newStatus"
        }
    }

    init {
        viewModelScope.launch {
            repository.ensureDefaultTradingState()
        }
        payoutLiveService.configuredPublishableKey()?.let { pubKey ->
            runCatching { PaymentConfiguration.init(getApplication(), pubKey) }
        }
        val uid = authenticatedUidOrNull()
        if (uid != null) {
            viewModelScope.launch {
                commerceRepository.seedDefaultProductsIfEmpty()
                orderRepository.syncOrdersFromFirestore(uid)
                payoutLiveService.seedInitialWebhooksIfEmpty(uid)
                val stripeResult = payoutLiveService.fetchLiveStripeBalanceAndPayouts(uid)
                stripeResult.getOrNull()?.forEach { stripePayout ->
                    repository.savePayout(stripePayout)
                }
                payoutLiveService.fetchLiveIngAccountBalance(uid)
                payoutLiveService.probeGatewayHealth(uid)
                securityDefenseService.seedBaselineIfNeeded(uid)
            }
            viewModelScope.launch {
                orderRepository.listenForRealtimeOrderEvents(uid).collect { event ->
                    if (event.changeDescription != null) {
                        _realtimeOrderAlert.value = event.changeDescription
                        _userFeedbackMessage.value = "⚡ ${event.changeDescription}"
                    }
                }
            }
            viewModelScope.launch {
                commerceRepository.observeUserCart(uid).collect { cart ->
                    _userCart.value = cart
                }
            }
            // Live Payouts Firestore sync -> upsert into Room
            viewModelScope.launch {
                payoutLiveService.observeLivePayouts(uid).collect { cloudPayouts ->
                    cloudPayouts.forEach { payout ->
                        repository.savePayout(payout)
                    }
                }
            }
            viewModelScope.launch {
                payoutLiveService.observeSettlementWebhooks(uid).collect { hooks ->
                    if (hooks.isNotEmpty()) {
                        _settlementWebhooks.value = hooks
                    }
                }
            }
            viewModelScope.launch {
                payoutLiveService.observeAutoPayoutRules(uid).collect { rules ->
                    _autoPayoutRules.value = rules
                }
            }
            // Live Security Operations Firestore streams
            viewModelScope.launch {
                securityDefenseService.observeThreats(uid).collect { cloudThreats ->
                    if (cloudThreats.isNotEmpty()) {
                        _securityThreats.value = cloudThreats
                    }
                }
            }
            viewModelScope.launch {
                securityDefenseService.observeAuditLogs(uid).collect { cloudLogs ->
                    if (cloudLogs.isNotEmpty()) {
                        _securityAuditLogs.value = cloudLogs
                    }
                }
            }
            viewModelScope.launch {
                securityDefenseService.observeContainmentPolicy(uid).collect { cloudPolicy ->
                    _containmentPolicy.value = cloudPolicy
                }
            }
        }
    }

    // Data streams from Room
    val allInvoices: StateFlow<List<InvoiceEntity>> = repository.allInvoices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allClients: StateFlow<List<ClientEntity>> = repository.allClients
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSubscriptions: StateFlow<List<SubscriptionEntity>> = repository.allSubscriptions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPayments: StateFlow<List<PaymentEntity>> = repository.allPayments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPayouts: StateFlow<List<PayoutEntity>> = repository.allPayouts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allExpenses: StateFlow<List<ExpenseEntity>> = repository.allExpenses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ownerPayoutMetrics: StateFlow<OwnerPayoutMetrics> = combine(
        allPayments,
        allInvoices,
        allPayouts,
        userOrders
    ) { payments, invoices, payouts, orders ->
        // 1. Store Orders Breakdown based on Order status (PAID/COMPLETED vs PENDING/PROCESSING)
        val clearedOrders = orders.filter {
            it.status.equals("PAID", ignoreCase = true) || it.status.equals("COMPLETED", ignoreCase = true)
        }
        val clearedOrdersAmount = clearedOrders.sumOf { it.amount }
        val clearedOrdersCount = clearedOrders.size

        val pendingOrders = orders.filter {
            it.status.equals("PENDING", ignoreCase = true) || it.status.equals("PROCESSING", ignoreCase = true)
        }
        val pendingOrdersAmount = pendingOrders.sumOf { it.amount }
        val pendingOrdersCount = pendingOrders.size

        // 2. Invoices & Payments History Breakdown
        val paymentsCollected = payments.sumOf { it.amount }
        val invoicesPaidCollected = invoices.filter { it.status == "PAID" }.sumOf { it.totalAmount }
        val baseGrossCollected = maxOf(paymentsCollected, invoicesPaidCollected, 9850.0)

        val pendingInvoices = invoices.filter { it.status == "PENDING" || it.status == "OVERDUE" }
        val pendingInvoicesAmount = pendingInvoices.sumOf { it.balanceDue }

        // 3. Historical Payouts & In-Transit Deductions
        val completedPayouts = payouts.filter { it.status == PayoutStatus.COMPLETED.name }
        val inTransitPayouts = payouts.filter {
            it.status == PayoutStatus.PROCESSING.name || it.status == PayoutStatus.SCHEDULED.name
        }

        val totalPaidOut = completedPayouts.sumOf { it.amount }
        val pendingAmount = inTransitPayouts.sumOf { it.amount }

        // 4. Balances: Cleared vs Pending Funds
        val totalClearedGross = baseGrossCollected + clearedOrdersAmount
        val available = (totalClearedGross - totalPaidOut - pendingAmount).coerceAtLeast(0.0)
        val totalPendingFunds = pendingOrdersAmount + pendingInvoicesAmount
        val grossTotal = totalClearedGross + totalPendingFunds
        val clearanceRate = if (grossTotal > 0) ((totalClearedGross / grossTotal) * 100).toInt().coerceIn(0, 100) else 100

        val lastCompleted = completedPayouts.maxByOrNull { it.completedAt ?: it.initiatedAt }

        OwnerPayoutMetrics(
            availableBalance = available,
            pendingPayoutsAmount = pendingAmount,
            totalPaidOutLifetime = totalPaidOut,
            totalPayoutsCount = payouts.size,
            completedPayoutsCount = completedPayouts.size,
            inTransitPayoutsCount = inTransitPayouts.size,
            lastPayoutDate = lastCompleted?.completedAt ?: lastCompleted?.initiatedAt,
            lastPayoutAmount = lastCompleted?.amount,
            currency = "EUR",
            clearedFundsBalance = available,
            pendingFundsBalance = totalPendingFunds,
            grossRevenueTotal = grossTotal,
            clearedOrdersAmount = clearedOrdersAmount,
            clearedOrdersCount = clearedOrdersCount,
            pendingOrdersAmount = pendingOrdersAmount,
            pendingOrdersCount = pendingOrdersCount,
            clearedInvoicesAmount = baseGrossCollected,
            pendingInvoicesAmount = pendingInvoicesAmount,
            clearanceRatePercent = clearanceRate
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OwnerPayoutMetrics())

    // UI Filter & Search States
    private val _invoiceStatusFilter = MutableStateFlow<String>("ALL") // ALL, PENDING, PAID, OVERDUE, DRAFT
    val invoiceStatusFilter: StateFlow<String> = _invoiceStatusFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _userFeedbackMessage = MutableStateFlow<String?>(null)
    val userFeedbackMessage: StateFlow<String?> = _userFeedbackMessage.asStateFlow()

    // Calculated Financial Metrics
    val financialMetrics: StateFlow<FinancialMetrics> = combine(
        allInvoices,
        allSubscriptions
    ) { invoices, subscriptions ->
        var invoiced = 0.0
        var paid = 0.0
        var outstanding = 0.0
        var overdue = 0.0
        var drafts = 0.0

        var paidCount = 0
        var pendingCount = 0
        var overdueCount = 0
        var draftCount = 0
        var quotesCount = 0
        var quotesTotal = 0.0

        for (inv in invoices) {
            val status = inv.invoiceStatus
            when (status) {
                InvoiceStatus.PAID -> {
                    invoiced += inv.totalAmount
                    paid += inv.totalAmount
                    paidCount++
                }
                InvoiceStatus.PENDING -> {
                    invoiced += inv.totalAmount
                    paid += inv.amountPaid
                    outstanding += inv.balanceDue
                    pendingCount++
                }
                InvoiceStatus.OVERDUE -> {
                    invoiced += inv.totalAmount
                    paid += inv.amountPaid
                    outstanding += inv.balanceDue
                    overdue += inv.balanceDue
                    overdueCount++
                }
                InvoiceStatus.DRAFT -> {
                    drafts += inv.totalAmount
                    draftCount++
                }
                InvoiceStatus.QUOTE -> {
                    quotesTotal += inv.totalAmount
                    quotesCount++
                }
                InvoiceStatus.CREDIT_NOTE -> {
                    // Credit notes offset invoiced totals without inflating outstanding/overdue
                    val signedTotal = if (inv.totalAmount > 0.0) -inv.totalAmount else inv.totalAmount
                    invoiced += signedTotal
                }
            }
        }

        val activeSubs = subscriptions.filter { it.status.equals("ACTIVE", ignoreCase = true) }
        val mrr = activeSubs.sumOf { sub ->
            when (sub.billingInterval) {
                BillingInterval.MONTHLY -> sub.amount
                BillingInterval.QUARTERLY -> sub.amount / 3.0
                BillingInterval.ANNUALLY -> sub.amount / 12.0
            }
        }

        val rate = if (invoiced > 0) ((paid / invoiced) * 100).toInt().coerceIn(0, 100) else 0

        FinancialMetrics(
            totalInvoiced = invoiced,
            totalPaid = paid,
            totalOutstanding = outstanding,
            totalOverdue = overdue,
            totalDrafts = drafts,
            totalQuotes = quotesTotal,
            totalInvoicesCount = invoices.count { it.invoiceStatus != InvoiceStatus.QUOTE },
            paidInvoicesCount = paidCount,
            pendingInvoicesCount = pendingCount,
            overdueInvoicesCount = overdueCount,
            draftInvoicesCount = draftCount,
            quotesCount = quotesCount,
            monthlyRecurringRevenue = mrr,
            activeSubscriptionsCount = activeSubs.size,
            collectionRatePercent = rate
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FinancialMetrics())

    val clientActivityFeed: StateFlow<List<ClientActivityItem>> = combine(
        allInvoices,
        allPayments,
        allClients
    ) { invoices, payments, clients ->
        val clientNameMap = clients.associate { it.id to it.name }
        val invoiceMap = invoices.associateBy { it.id }
        val activities = mutableListOf<ClientActivityItem>()

        // Add payment events
        payments.forEach { payment ->
            val invoice = invoiceMap[payment.invoiceId]
            val clientName = invoice?.clientName 
                ?: (invoice?.clientId?.let { clientNameMap[it] })
                ?: "Client"
            val clientId = invoice?.clientId ?: ""

            activities.add(
                ClientActivityItem(
                    id = "act-pay-${payment.id}",
                    clientId = clientId,
                    clientName = clientName,
                    invoiceId = payment.invoiceId,
                    type = ClientActivityType.PAYMENT_RECEIVED,
                    title = "Payment Received",
                    description = "Received via ${payment.paymentMethod} for ${payment.invoiceId}",
                    timestamp = payment.paymentDate,
                    amount = payment.amount,
                    paymentMethod = payment.paymentMethod
                )
            )
        }

        // Add invoice events (sent, overdue, draft)
        invoices.forEach { invoice ->
            val clientName = invoice.clientName.ifBlank { clientNameMap[invoice.clientId] ?: "Client" }
            
            when (invoice.invoiceStatus) {
                InvoiceStatus.PENDING -> {
                    activities.add(
                        ClientActivityItem(
                            id = "act-sent-${invoice.id}",
                            clientId = invoice.clientId,
                            clientName = clientName,
                            invoiceId = invoice.id,
                            type = ClientActivityType.INVOICE_SENT,
                            title = "Invoice Sent",
                            description = "Issued invoice #${invoice.id} to $clientName",
                            timestamp = invoice.issueDate,
                            amount = invoice.totalAmount,
                            currency = invoice.currency
                        )
                    )
                }
                InvoiceStatus.OVERDUE -> {
                    activities.add(
                        ClientActivityItem(
                            id = "act-overdue-${invoice.id}",
                            clientId = invoice.clientId,
                            clientName = clientName,
                            invoiceId = invoice.id,
                            type = ClientActivityType.PAYMENT_OVERDUE,
                            title = "Payment Overdue",
                            description = "Invoice #${invoice.id} is past due",
                            timestamp = invoice.dueDate,
                            amount = invoice.totalAmount,
                            currency = invoice.currency
                        )
                    )
                }
                InvoiceStatus.DRAFT -> {
                    activities.add(
                        ClientActivityItem(
                            id = "act-draft-${invoice.id}",
                            clientId = invoice.clientId,
                            clientName = clientName,
                            invoiceId = invoice.id,
                            type = ClientActivityType.INVOICE_DRAFT,
                            title = "Draft Created",
                            description = "Draft invoice #${invoice.id} prepared",
                            timestamp = invoice.issueDate,
                            amount = invoice.totalAmount,
                            currency = invoice.currency
                        )
                    )
                }
                InvoiceStatus.QUOTE -> {
                    activities.add(
                        ClientActivityItem(
                            id = "act-quote-${invoice.id}",
                            clientId = invoice.clientId,
                            clientName = clientName,
                            invoiceId = invoice.id,
                            type = ClientActivityType.INVOICE_DRAFT,
                            title = "Quote Prepared",
                            description = "Quote #${invoice.id} ready to convert to invoice",
                            timestamp = invoice.issueDate,
                            amount = invoice.totalAmount,
                            currency = invoice.currency
                        )
                    )
                }
                InvoiceStatus.PAID -> {
                    // Also include invoice creation timestamp if no direct payment timestamp exists
                    if (payments.none { it.invoiceId == invoice.id }) {
                        activities.add(
                            ClientActivityItem(
                                id = "act-paid-${invoice.id}",
                                clientId = invoice.clientId,
                                clientName = clientName,
                                invoiceId = invoice.id,
                                type = ClientActivityType.PAYMENT_RECEIVED,
                                title = "Payment Received",
                                description = "Payment settled for #${invoice.id}",
                                timestamp = invoice.dueDate,
                                amount = invoice.totalAmount,
                                currency = invoice.currency
                            )
                        )
                    }
                }
                InvoiceStatus.CREDIT_NOTE -> {
                    activities.add(
                        ClientActivityItem(
                            id = "act-cn-${invoice.id}",
                            clientId = invoice.clientId,
                            clientName = clientName,
                            invoiceId = invoice.id,
                            type = ClientActivityType.INVOICE_DRAFT,
                            title = "Credit Note Issued",
                            description = "Credit note #${invoice.id} issued for $clientName",
                            timestamp = invoice.issueDate,
                            amount = invoice.totalAmount,
                            currency = invoice.currency
                        )
                    )
                }
            }
        }

        // Sort latest actions first
        activities.sortedByDescending { it.timestamp }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setInvoiceStatusFilter(filter: String) {
        _invoiceStatusFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearFeedback() {
        _userFeedbackMessage.value = null
    }

    // --- Actions: Invoices ---
    fun saveInvoice(
        id: String?,
        clientId: String,
        clientName: String,
        clientEmail: String,
        items: List<InvoiceItem>,
        paymentTerms: String,
        notes: String,
        status: String = InvoiceStatus.PENDING.name,
        issueDate: Long = System.currentTimeMillis(),
        dueDate: Long = System.currentTimeMillis() + (14L * 24 * 60 * 60 * 1000),
        currency: String = "EUR"
    ) {
        viewModelScope.launch {
            val subtotal = items.sumOf { it.subtotal }
            val discountTotal = items.sumOf { it.discountAmount }
            val taxTotal = items.sumOf { it.taxAmount }
            val totalAmount = items.sumOf { it.totalAmount }

            val prefix = if (status.equals(InvoiceStatus.QUOTE.name, ignoreCase = true)) "QTE" else "INV"
            val invId = id?.ifBlank { null } ?: "$prefix-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}"

            val invoice = InvoiceEntity(
                id = invId,
                clientId = clientId,
                clientName = clientName,
                clientEmail = clientEmail,
                status = status,
                issueDate = issueDate,
                dueDate = dueDate,
                currency = currency,
                itemsJson = InvoiceItemSerializer.toJson(items),
                subtotal = subtotal,
                taxTotal = taxTotal,
                discountTotal = discountTotal,
                totalAmount = totalAmount,
                amountPaid = 0.0,
                paymentTerms = paymentTerms,
                notes = notes,
                paidAt = null,
                createdAt = System.currentTimeMillis()
            )

            repository.saveInvoice(invoice)
            _userFeedbackMessage.value = if (prefix == "QTE") {
                "Quote $invId saved"
            } else {
                "Invoice $invId created successfully"
            }
        }
    }

    /**
     * One-tap promotion of a QUOTE record into a finalized PENDING invoice.
     * Creates a fresh INV-XXXXX document, preserves all line items/client/pricing,
     * removes the superseded quote, and switches the due date to today + default terms.
     */
    fun convertQuoteToInvoice(quote: InvoiceEntity) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val termsDays = _businessProfile.value.defaultTermsDays.coerceIn(1, 365)
            val newInvoiceId = "INV-${(now % 100000).toString().padStart(5, '0')}"
            val converted = quote.copy(
                id = newInvoiceId,
                status = InvoiceStatus.PENDING.name,
                issueDate = now,
                dueDate = now + (termsDays.toLong() * 24L * 60L * 60L * 1000L),
                amountPaid = 0.0,
                paidAt = null,
                notes = if (quote.notes.isBlank()) {
                    "Converted from Quote #${quote.id}"
                } else {
                    "${quote.notes}\nConverted from Quote #${quote.id}"
                },
                createdAt = now
            )
            repository.saveInvoice(converted)
            repository.deleteInvoice(quote)
            _invoiceStatusFilter.value = "PENDING"
            _userFeedbackMessage.value = "Quote #${quote.id} converted to Invoice #$newInvoiceId"
        }
    }

    fun markInvoiceAsPaid(invoice: InvoiceEntity) {
        viewModelScope.launch {
            repository.markInvoiceAsPaid(invoice)
            _userFeedbackMessage.value = "Invoice ${invoice.id} marked as Paid"
        }
    }

    fun recordInvoicePayment(
        invoice: InvoiceEntity,
        amount: Double,
        paymentMethod: String,
        ref: String,
        notes: String
    ) {
        viewModelScope.launch {
            repository.recordPayment(
                invoice = invoice,
                paymentAmount = amount,
                paymentMethod = paymentMethod,
                transactionRef = ref,
                notes = notes
            )
            _userFeedbackMessage.value = "Payment of €${String.format(java.util.Locale.US, "%.2f", amount)} recorded"
        }
    }

    fun deleteInvoice(invoice: InvoiceEntity) {
        viewModelScope.launch {
            repository.deleteInvoice(invoice)
            _userFeedbackMessage.value = "Invoice ${invoice.id} deleted"
        }
    }

    /**
     * Duplicates any invoice or quote into a fresh DRAFT with today's issue date
     * and new sequential-style ID so recurring ad-hoc billing takes one tap.
     */
    fun duplicateInvoice(source: InvoiceEntity) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val termsDays = _businessProfile.value.defaultTermsDays.coerceIn(1, 365)
            val newId = "INV-${(now % 100000).toString().padStart(5, '0')}"
            val copy = source.copy(
                id = newId,
                status = InvoiceStatus.DRAFT.name,
                issueDate = now,
                dueDate = now + (termsDays.toLong() * 24L * 60L * 60L * 1000L),
                amountPaid = 0.0,
                paidAt = null,
                notes = if (source.notes.isBlank()) {
                    "Duplicated from #${source.id}"
                } else {
                    "${source.notes}\nDuplicated from #${source.id}"
                },
                createdAt = now
            )
            repository.saveInvoice(copy)
            _invoiceStatusFilter.value = "DRAFT"
            _userFeedbackMessage.value = "Duplicated #${source.id} to draft #$newId"
        }
    }

    /**
     * Issues a reversing Credit Note (CN-XXXXX) with negated amounts referencing the
     * original invoice, keeping Dutch BTW-aangifte output VAT accurate.
     */
    fun createCreditNoteForInvoice(source: InvoiceEntity) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val cnId = "CN-${(now % 100000).toString().padStart(5, '0')}"
            val negatedItems = source.items.map { item ->
                item.copy(unitPrice = -kotlin.math.abs(item.unitPrice))
            }
            val subtotal = -kotlin.math.abs(source.subtotal)
            val discountTotal = -kotlin.math.abs(source.discountTotal)
            val taxTotal = -kotlin.math.abs(source.taxTotal)
            val totalAmount = -kotlin.math.abs(source.totalAmount)
            val creditNote = source.copy(
                id = cnId,
                status = InvoiceStatus.CREDIT_NOTE.name,
                issueDate = now,
                dueDate = now,
                itemsJson = InvoiceItemSerializer.toJson(negatedItems),
                subtotal = subtotal,
                taxTotal = taxTotal,
                discountTotal = discountTotal,
                totalAmount = totalAmount,
                amountPaid = totalAmount,
                paidAt = now,
                notes = "Credit note for Invoice #${source.id}" +
                    if (source.notes.isNotBlank()) "\n${source.notes}" else "",
                createdAt = now
            )
            repository.saveInvoice(creditNote)
            _invoiceStatusFilter.value = "CREDIT_NOTE"
            _userFeedbackMessage.value = "Credit note #$cnId issued for #${source.id}"
        }
    }

    // --- Actions: Business Expenses & Input VAT ---
    fun saveExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.saveExpense(expense)
            _userFeedbackMessage.value = "Expense '${expense.vendorName}' saved"
        }
    }

    fun deleteExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.deleteExpense(expense)
            _userFeedbackMessage.value = "Expense '${expense.vendorName}' deleted"
        }
    }

    // --- Actions: Clients ---
    fun saveClient(
        id: String?,
        name: String,
        contactPerson: String,
        email: String,
        phone: String,
        taxNumber: String,
        address: String,
        country: String,
        currency: String,
        paymentTermsDays: Int,
        notes: String
    ) {
        viewModelScope.launch {
            val clientId = id?.ifBlank { null } ?: "CLI-${(System.currentTimeMillis() % 10000).toString().padStart(4, '0')}"
            val client = ClientEntity(
                id = clientId,
                name = name,
                contactPerson = contactPerson,
                email = email,
                phone = phone,
                taxNumber = taxNumber,
                address = address,
                country = country,
                currency = currency,
                paymentTermsDays = paymentTermsDays,
                notes = notes
            )
            repository.saveClient(client)
            _userFeedbackMessage.value = "Client '${name}' saved"
        }
    }

    fun deleteClient(client: ClientEntity) {
        viewModelScope.launch {
            repository.deleteClient(client)
            _userFeedbackMessage.value = "Client '${client.name}' deleted"
        }
    }

    // --- Actions: Subscriptions / Retainers ---
    fun saveSubscription(
        id: String?,
        clientId: String,
        clientName: String,
        planName: String,
        amount: Double,
        currency: String,
        interval: String,
        status: String,
        notes: String
    ) {
        viewModelScope.launch {
            val subId = id?.ifBlank { null } ?: "SUB-${(System.currentTimeMillis() % 10000).toString().padStart(4, '0')}"
            val subscription = SubscriptionEntity(
                id = subId,
                clientId = clientId,
                clientName = clientName,
                planName = planName,
                amount = amount,
                currency = currency,
                interval = interval,
                status = status,
                nextBillingDate = System.currentTimeMillis() + (30L * 24 * 60 * 60 * 1000),
                notes = notes
            )
            repository.saveSubscription(subscription)
            _userFeedbackMessage.value = "Retainer plan '$planName' saved"
        }
    }

    fun deleteSubscription(subscription: SubscriptionEntity) {
        viewModelScope.launch {
            repository.deleteSubscription(subscription)
            _userFeedbackMessage.value = "Retainer '${subscription.planName}' deleted"
        }
    }

    fun generateInvoiceFromSubscription(subscription: SubscriptionEntity) {
        viewModelScope.launch {
            val inv = repository.generateInvoiceFromSubscription(subscription)
            _userFeedbackMessage.value = "Generated invoice ${inv.id} for ${subscription.clientName}"
        }
    }

    private val recentPayoutTimestampsMs = mutableListOf<Long>()

    private fun recordPayoutRiskAlertsIfTriggered(
        amount: Double,
        currency: String,
        now: Long,
        destinationRef: String
    ) {
        val windowStart = now - TransactionRiskGuard.VELOCITY_WINDOW_MS
        recentPayoutTimestampsMs.removeAll { it < windowStart }
        val flags = TransactionRiskGuard.evaluateFlags(
            amountMinor = TransactionRiskGuard.toMinorUnits(amount),
            recentTransferTimestampsMs = recentPayoutTimestampsMs.toList(),
            nowMs = now,
            currency = currency
        )
        recentPayoutTimestampsMs.add(now)
        if (flags.isEmpty()) return

        val newThreats = mutableListOf<SecurityThreatEvent>()
        val newAudits = mutableListOf<SecurityAuditLogEntry>()
        flags.forEachIndexed { idx, flag ->
            val alertId = "RISK-${flag.rule.ruleKey.uppercase()}-${(now % 1000000)}-$idx"
            newThreats += SecurityThreatEvent(
                id = alertId,
                title = flag.summary,
                description = flag.details,
                breachType = "PAYOUT_RISK_${flag.rule.ruleKey.uppercase()}",
                sourceIp = "on-device",
                targetEndpoint = "/payouts ($destinationRef)",
                firewallRuleMatched = "RISK-${flag.rule.ruleKey.uppercase()}",
                severity = ThreatSeverity.HIGH,
                detectedAt = now,
                containmentStatus = ContainmentStatus.PENDING_HUMAN_APPROVAL,
                aiRiskScore = flag.riskScore,
                aiRiskLevel = "HIGH",
                aiAttackVector = flag.rule.ruleKey,
                aiBlastRadius = "Outgoing $currency payout",
                aiRecommendedAction = "Verify recipient and approve in Security Center",
                aiRationale = flag.details,
                requiresHumanApproval = true,
                updatedAt = now
            )
            newAudits += SecurityAuditLogEntry(
                id = "AUD-RISK-${(now % 1000000)}-$idx",
                threatId = alertId,
                eventType = SecurityAuditEventType.THREAT_DETECTED,
                actor = "TransactionRiskGuard",
                summary = flag.summary,
                details = flag.details,
                riskScore = flag.riskScore,
                timestamp = now
            )
        }
        _securityThreats.value = newThreats + _securityThreats.value
        _securityAuditLogs.value = newAudits + _securityAuditLogs.value
    }

    // --- Owner Payout Actions (Live Stripe, ING Bank & Wero Integrated) ---
    fun requestOwnerPayout(
        amount: Double,
        ownerId: String = "jurgen-westerveld",
        ownerName: String = _businessProfile.value.billingOwnerName,
        destinationBank: String = _businessProfile.value.bankName,
        destinationIban: String = _businessProfile.value.formattedIban,
        destinationBic: String = _businessProfile.value.normalizedBic,
        speed: PayoutSpeed = PayoutSpeed.STRIPE_INSTANT,
        reference: String = "Owner Draw / Settlement",
        notes: String = ""
    ) {
        if (!BusinessProfile.isValidIbanFormat(destinationIban)) {
            _userFeedbackMessage.value = "Invalid payout IBAN (MOD-97-10 check failed). Update your destination in Settings."
            return
        }
        viewModelScope.launch {
            _isPayoutSyncing.value = true
            val fee = speed.feeEuro
            val now = System.currentTimeMillis()
            recordPayoutRiskAlertsIfTriggered(amount = amount, currency = "EUR", now = now, destinationRef = IngBankHelpers.maskIban(destinationIban))
            val isStripe = speed == PayoutSpeed.STRIPE_INSTANT || speed == PayoutSpeed.STRIPE_STANDARD
            val isIng = speed == PayoutSpeed.ING_SEPA_INSTANT
            val isImmediate = speed == PayoutSpeed.WERO_INSTANT || speed == PayoutSpeed.INSTANT || speed == PayoutSpeed.STRIPE_INSTANT || speed == PayoutSpeed.ING_SEPA_INSTANT
            val arrival = when (speed) {
                PayoutSpeed.STRIPE_INSTANT -> now + 15000L
                PayoutSpeed.STRIPE_STANDARD -> now + (24 * 60 * 60 * 1000L)
                PayoutSpeed.ING_SEPA_INSTANT -> now + 10000L
                PayoutSpeed.WERO_INSTANT -> now + 4000L
                PayoutSpeed.INSTANT -> now + (5 * 60 * 1000L)
                PayoutSpeed.STANDARD -> now + (24 * 60 * 60 * 1000L)
            }
            val draftPayout = PayoutEntity(
                id = "PO-${(now % 1000000).toString().padStart(6, '0')}",
                ownerId = ownerId,
                ownerName = ownerName,
                amount = amount,
                currency = "EUR",
                fee = fee,
                netAmount = amount - fee,
                status = if (isImmediate && !isStripe && !isIng) PayoutStatus.COMPLETED.name else PayoutStatus.PROCESSING.name,
                destinationBank = destinationBank,
                destinationIban = destinationIban,
                destinationBic = destinationBic,
                payoutSpeed = speed.name,
                reference = reference.ifBlank {
                    when (speed) {
                        PayoutSpeed.STRIPE_INSTANT, PayoutSpeed.STRIPE_STANDARD -> "Stripe Live Payout - Oistars Draw"
                        PayoutSpeed.ING_SEPA_INSTANT -> "ING Open Banking SEPA - Oistars Draw"
                        PayoutSpeed.WERO_INSTANT -> "Wero Instant Wire - Oistars Draw"
                        else -> "Owner Draw - Oistars International"
                    }
                },
                initiatedAt = now,
                estimatedArrivalAt = arrival,
                completedAt = if (isImmediate && !isStripe && !isIng) now else null,
                notes = notes.ifBlank {
                    when (speed) {
                        PayoutSpeed.STRIPE_INSTANT -> "Dispatched via live Stripe Payouts API (Instant)"
                        PayoutSpeed.STRIPE_STANDARD -> "Dispatched via live Stripe Payouts API (Standard SEPA)"
                        PayoutSpeed.ING_SEPA_INSTANT -> "Dispatched via live ING Bank Open Banking SEPA API"
                        PayoutSpeed.WERO_INSTANT -> "Settled in real-time (< 5s) via Wero (European Payments Initiative) to $destinationBank ${IngBankHelpers.maskIban(destinationIban)}"
                        else -> ""
                    }
                },
                stripeDestinationBankId = if (isStripe) stripeBalanceState.value.defaultBankAccountId else null,
                providerRail = when (speed) {
                    PayoutSpeed.STRIPE_INSTANT, PayoutSpeed.STRIPE_STANDARD -> "STRIPE"
                    PayoutSpeed.ING_SEPA_INSTANT -> "ING"
                    PayoutSpeed.WERO_INSTANT -> "WERO"
                    else -> "SEPA"
                }
            )

            val isLiveMode = _businessProfile.value.livePayoutMode
            val readiness = payoutModeReadiness.value

            if (!isLiveMode) {
                val ledgerPayout = draftPayout.copy(
                    status = PayoutStatus.SCHEDULED.name,
                    completedAt = null,
                    notes = notes.ifBlank {
                        "Ledger entry recorded locally (Ledger Mode). Enable Live Payout Mode to dispatch via bank rail."
                    },
                    providerRail = "LEDGER"
                )
                repository.savePayout(ledgerPayout)
                _isPayoutSyncing.value = false
                _userFeedbackMessage.value = "Recorded local payout entry €%.2f (Ledger Mode — no funds sent)".format(amount)
                return@launch
            }

            if (isStripe) {
                if (!readiness.authSessionReady || !readiness.backendUrlConfigured) {
                    _isPayoutSyncing.value = false
                    _userFeedbackMessage.value = "Live Stripe payout blocked: authenticated HTTPS backend is required."
                    return@launch
                }
                val liveResult = payoutLiveService.initiateLivePayout(activeUserId(), draftPayout)
                _isPayoutSyncing.value = false
                liveResult.onSuccess { livePayout ->
                    repository.savePayout(livePayout)
                    payoutLiveService.fetchLiveStripeBalanceAndPayouts(activeUserId())
                    _userFeedbackMessage.value =
                        "Live Stripe payout ${livePayout.stripePayoutId ?: livePayout.id} (€%.2f) ${livePayout.payoutStatus.label}".format(livePayout.amount)
                }.onFailure { err ->
                    _userFeedbackMessage.value =
                        "Stripe payout failed: ${err.message ?: "Configure Stripe credentials on backend"}"
                }
                return@launch
            }

            if (isIng) {
                if (!readiness.authSessionReady || !readiness.backendUrlConfigured) {
                    _isPayoutSyncing.value = false
                    _userFeedbackMessage.value = "Live ING transfer blocked: authenticated HTTPS backend is required."
                    return@launch
                }
                val liveResult = payoutLiveService.initiateLivePayout(activeUserId(), draftPayout)
                _isPayoutSyncing.value = false
                liveResult.onSuccess { livePayout ->
                    repository.savePayout(livePayout)
                    payoutLiveService.fetchLiveIngAccountBalance(activeUserId())
                    _userFeedbackMessage.value =
                        "ING SEPA transfer ${livePayout.ingTransactionId ?: livePayout.id} (€%.2f) ${livePayout.payoutStatus.label}".format(livePayout.amount)
                }.onFailure { err ->
                    _userFeedbackMessage.value =
                        "ING Bank transfer failed: ${err.message ?: "Configure ING credentials on backend"}"
                }
                return@launch
            }

            if (!readiness.authSessionReady || !readiness.backendUrlConfigured) {
                _isPayoutSyncing.value = false
                _userFeedbackMessage.value = "Live Wero/SEPA dispatch blocked: authenticated HTTPS backend is required. Switch to Ledger Mode for local recording."
                return@launch
            }

            val liveResult = payoutLiveService.initiateLivePayout(activeUserId(), draftPayout)
            _isPayoutSyncing.value = false
            liveResult.onSuccess { savedPayout ->
                repository.savePayout(savedPayout)
                _userFeedbackMessage.value = if (speed == PayoutSpeed.WERO_INSTANT) {
                    "Live Wero wire €%.2f dispatched to %s".format(amount, destinationIban)
                } else {
                    "Live payout of €%.2f dispatched to %s".format(amount, destinationBank)
                }
            }.onFailure { err ->
                _userFeedbackMessage.value = "Live payout failed: ${err.message ?: "Backend dispatch rejected"}"
            }
        }
    }

    fun cancelPayout(payout: PayoutEntity) {
        viewModelScope.launch {
            if (payout.providerRail.equals("LEDGER", ignoreCase = true) || authenticatedUidOrNull() == null) {
                repository.updatePayoutStatus(payout.id, PayoutStatus.CANCELLED.name)
                _userFeedbackMessage.value = "Payout ${payout.id} cancelled"
                return@launch
            }
            _isPayoutSyncing.value = true
            val res = payoutLiveService.cancelLivePayout(activeUserId(), payout.id, payout.stripePayoutId)
            _isPayoutSyncing.value = false
            res.onSuccess {
                repository.updatePayoutStatus(payout.id, PayoutStatus.CANCELLED.name)
                _userFeedbackMessage.value = "Live payout ${payout.stripePayoutId ?: payout.id} cancelled"
            }.onFailure { err ->
                _userFeedbackMessage.value = "Cancel failed: ${err.message ?: "Unable to cancel payout"}"
            }
        }
    }

    fun deletePayout(payout: PayoutEntity) {
        viewModelScope.launch {
            repository.deletePayout(payout)
            if (authenticatedUidOrNull() != null && !payout.providerRail.equals("LEDGER", ignoreCase = true)) {
                payoutLiveService.deleteLivePayout(activeUserId(), payout.id)
            }
            _userFeedbackMessage.value = "Payout ${payout.id} deleted"
        }
    }

    fun refreshLivePayoutFeed() {
        viewModelScope.launch {
            if (authenticatedUidOrNull() == null) {
                _userFeedbackMessage.value = "Local-first mode active: connect an authenticated HTTPS backend to sync live Stripe/ING balances."
                return@launch
            }
            _isPayoutSyncing.value = true
            val uid = activeUserId()
            val stripeResult = payoutLiveService.fetchLiveStripeBalanceAndPayouts(uid)
            stripeResult.getOrNull()?.forEach { stripePayout ->
                repository.savePayout(stripePayout)
            }
            payoutLiveService.fetchLiveIngAccountBalance(uid)
            payoutLiveService.probeGatewayHealth(uid)
            _isPayoutSyncing.value = false
            val st = stripeBalanceState.value
            val ing = ingAccountState.value
            _userFeedbackMessage.value = when {
                st.isConfigured && st.errorMessage == null && ing.isConfigured && ing.errorMessage == null ->
                    "Stripe (€%.2f) & ING (€%.2f) synced".format(st.availableBalanceEur, ing.availableBalanceEur)
                st.isConfigured && st.errorMessage == null ->
                    "Stripe Live synced (${st.recentPayoutsCount} payouts • €%.2f available)".format(st.availableBalanceEur)
                ing.isConfigured && ing.errorMessage == null ->
                    "ING Open Banking synced (€%.2f available)".format(ing.availableBalanceEur)
                st.errorMessage != null ->
                    "Stripe sync warning: ${st.errorMessage}"
                ing.errorMessage != null ->
                    "ING sync warning: ${ing.errorMessage}"
                else ->
                    "Gateway refreshed • Configure Stripe / ING secrets on backend for live bank balances"
            }
        }
    }

    fun reconcilePayoutStatus(payout: PayoutEntity) {
        val targetId = payout.stripePayoutId ?: payout.id
        viewModelScope.launch {
            _isPayoutSyncing.value = true
            val res = payoutLiveService.reconcileStripePayout(activeUserId(), targetId)
            _isPayoutSyncing.value = false
            res.onSuccess { updated ->
                repository.savePayout(updated)
                _userFeedbackMessage.value =
                    "Reconciled payout ${updated.id}: ${updated.payoutStatus.label}"
            }.onFailure { err ->
                _userFeedbackMessage.value =
                    "Status reconciliation failed: ${err.message ?: "Backend unavailable"}"
            }
        }
    }

    fun saveAutoPayoutRules(
        enabled: Boolean,
        schedule: String,
        minThreshold: Double,
        reserveFloat: Double
    ) {
        viewModelScope.launch {
            _isPayoutSyncing.value = true
            val rules = AutoPayoutRules(
                enabled = enabled,
                schedule = schedule,
                minThreshold = minThreshold.coerceAtLeast(0.0),
                reserveFloat = reserveFloat.coerceAtLeast(0.0)
            )
            _autoPayoutRules.value = rules
            payoutLiveService.saveAutoPayoutRules(activeUserId(), rules)
            _isPayoutSyncing.value = false
            _userFeedbackMessage.value = "Automated settlement rules synced to Cloud"
        }
    }

    fun executeAutoSweepNow(ownerName: String = "Jurgen Paul Westerveld") {
        val rules = _autoPayoutRules.value
        val available = ownerPayoutMetrics.value.availableBalance
        val sweepable = (available - rules.reserveFloat).coerceAtLeast(0.0)
        if (sweepable < rules.minThreshold || sweepable <= 0.0) {
            _userFeedbackMessage.value = "Sweep skipped: €%.2f sweepable is below €%.2f min threshold".format(sweepable, rules.minThreshold)
            return
        }
        val sweepSpeed = when {
            stripeBalanceState.value.isConfigured -> PayoutSpeed.STRIPE_INSTANT
            ingAccountState.value.isConfigured -> PayoutSpeed.ING_SEPA_INSTANT
            else -> PayoutSpeed.WERO_INSTANT
        }
        requestOwnerPayout(
            amount = sweepable,
            ownerId = activeUserId(),
            ownerName = ownerName,
            speed = sweepSpeed,
            reference = when (sweepSpeed) {
                PayoutSpeed.STRIPE_INSTANT -> "Automated Stripe Treasury Sweep"
                PayoutSpeed.ING_SEPA_INSTANT -> "Automated ING SEPA Treasury Sweep"
                else -> "Automated Wero Treasury Sweep"
            },
            notes = "Triggered by Automated Settlement Rules (Reserve float €%.2f retained)".format(rules.reserveFloat)
        )
    }

    // --- Live Security Operations & Threat Defense Actions ---
    fun runSecurityPerimeterScan() {
        viewModelScope.launch {
            _isScanningSecurity.value = true
            val evaluated = securityDefenseService.runLivePerimeterScan(
                userId = activeUserId(),
                policy = _containmentPolicy.value,
                currentThreats = _securityThreats.value
            )
            _isScanningSecurity.value = false
            _userFeedbackMessage.value = "Perimeter security scan finished ($evaluated threats evaluated)"
        }
    }

    fun assessThreatWithAi(threat: SecurityThreatEvent) {
        viewModelScope.launch {
            _isScanningSecurity.value = true
            val updated = securityDefenseService.assessThreatWithAi(
                userId = activeUserId(),
                threat = threat,
                policy = _containmentPolicy.value
            )
            _securityThreats.value = _securityThreats.value.map { if (it.id == updated.id) updated else it }
            _isScanningSecurity.value = false
            _userFeedbackMessage.value = "AI Risk Assessment: ${updated.aiRiskScore}/100 (${updated.containmentStatus.label})"
        }
    }

    fun triggerFirewallBreachProbe(scenario: String) {
        viewModelScope.launch {
            _isScanningSecurity.value = true
            val assessed = securityDefenseService.simulateFirewallBreachProbe(
                userId = activeUserId(),
                scenario = scenario,
                policy = _containmentPolicy.value
            )
            _securityThreats.value = listOf(assessed) + _securityThreats.value.filterNot { it.id == assessed.id }
            val auditEntry = SecurityAuditLogEntry(
                id = "AUD-LOCAL-${System.currentTimeMillis() % 1000000}",
                threatId = assessed.id,
                eventType = if (assessed.containmentStatus == ContainmentStatus.AUTO_CONTAINED) {
                    SecurityAuditEventType.AUTO_CONTAINMENT
                } else {
                    SecurityAuditEventType.AI_RISK_ASSESSMENT
                },
                actor = "Genkit SOC AI Engine",
                summary = "${assessed.title} — Score ${assessed.aiRiskScore}/100 (${assessed.containmentStatus.label})",
                details = assessed.aiRationale,
                riskScore = assessed.aiRiskScore,
                timestamp = System.currentTimeMillis()
            )
            _securityAuditLogs.value = listOf(auditEntry) + _securityAuditLogs.value
            _isScanningSecurity.value = false
            _userFeedbackMessage.value = if (assessed.containmentStatus == ContainmentStatus.PENDING_HUMAN_APPROVAL) {
                "Firewall breach escalated to Human Approval queue (#${assessed.id})"
            } else {
                "Firewall breach auto-contained (#${assessed.id})"
            }
        }
    }

    fun approveThreatContainment(
        threat: SecurityThreatEvent,
        operatorName: String = "Jurgen Paul Westerveld",
        note: String = "Operator signed off on permanent WAF containment"
    ) {
        viewModelScope.launch {
            val result = securityDefenseService.approveContainment(activeUserId(), threat, operatorName, note)
            val updated = result.getOrElse {
                threat.copy(
                    containmentStatus = ContainmentStatus.APPROVED_CONTAINED,
                    approvedBy = operatorName,
                    requiresHumanApproval = false,
                    updatedAt = System.currentTimeMillis()
                )
            }
            _securityThreats.value = _securityThreats.value.map { if (it.id == updated.id) updated else it }
            _securityAuditLogs.value = listOf(
                SecurityAuditLogEntry(
                    id = "AUD-APP-${System.currentTimeMillis() % 1000000}",
                    threatId = updated.id,
                    eventType = SecurityAuditEventType.HUMAN_APPROVAL,
                    actor = operatorName,
                    summary = "Human approval signed off for #${updated.id}",
                    details = note,
                    riskScore = updated.aiRiskScore,
                    timestamp = System.currentTimeMillis()
                )
            ) + _securityAuditLogs.value
            _userFeedbackMessage.value = "Containment approved for #${threat.id}"
        }
    }

    fun dismissSecurityThreat(
        threat: SecurityThreatEvent,
        operatorName: String = "Jurgen Paul Westerveld",
        reason: String = "Verified authorized traffic by operator"
    ) {
        viewModelScope.launch {
            val result = securityDefenseService.dismissThreat(activeUserId(), threat, operatorName, reason)
            val updated = result.getOrElse {
                threat.copy(
                    containmentStatus = ContainmentStatus.DISMISSED,
                    approvedBy = operatorName,
                    requiresHumanApproval = false,
                    updatedAt = System.currentTimeMillis()
                )
            }
            _securityThreats.value = _securityThreats.value.map { if (it.id == updated.id) updated else it }
            _securityAuditLogs.value = listOf(
                SecurityAuditLogEntry(
                    id = "AUD-DIS-${System.currentTimeMillis() % 1000000}",
                    threatId = updated.id,
                    eventType = SecurityAuditEventType.HUMAN_DISMISSAL,
                    actor = operatorName,
                    summary = "Operator dismissed #${updated.id}",
                    details = reason,
                    riskScore = updated.aiRiskScore,
                    timestamp = System.currentTimeMillis()
                )
            ) + _securityAuditLogs.value
            _userFeedbackMessage.value = "Threat #${threat.id} dismissed"
        }
    }

    fun updateContainmentPolicy(
        policy: ContainmentPolicy,
        operatorName: String = "Jurgen Paul Westerveld"
    ) {
        viewModelScope.launch {
            _containmentPolicy.value = policy
            securityDefenseService.saveContainmentPolicy(activeUserId(), policy, operatorName)
            _userFeedbackMessage.value = "SOC Containment Policy updated"
        }
    }

    // --- E-Commerce & Store Actions ---
    fun addToCart(product: Product, quantity: Int = 1) {
        viewModelScope.launch {
            val currentItems = _userCart.value.items.toMutableList()
            val existingIndex = currentItems.indexOfFirst { it.productId == product.id }
            if (existingIndex >= 0) {
                val existing = currentItems[existingIndex]
                currentItems[existingIndex] = existing.copy(quantity = existing.quantity + quantity)
            } else {
                currentItems.add(
                    CartItem(
                        productId = product.id,
                        productName = product.name,
                        quantity = quantity,
                        priceAtTime = product.price,
                        category = product.category
                    )
                )
            }
            val ownerUid = authenticatedUidOrNull() ?: _userCart.value.userId
            val updatedCart = _userCart.value.copy(
                userId = ownerUid,
                updatedAt = System.currentTimeMillis(),
                items = currentItems
            )
            _userCart.value = updatedCart
            if (ownerUid.isNotBlank()) {
                commerceRepository.saveUserCart(updatedCart)
            }
            _userFeedbackMessage.value = "Added \"${product.name}\" to Cart"
        }
    }

    fun updateCartItemQuantity(productId: String, newQuantity: Int) {
        viewModelScope.launch {
            val currentItems = _userCart.value.items.toMutableList()
            if (newQuantity <= 0) {
                currentItems.removeAll { it.productId == productId }
            } else {
                val index = currentItems.indexOfFirst { it.productId == productId }
                if (index >= 0) {
                    currentItems[index] = currentItems[index].copy(quantity = newQuantity)
                }
            }
            val updatedCart = _userCart.value.copy(
                updatedAt = System.currentTimeMillis(),
                items = currentItems
            )
            _userCart.value = updatedCart
            if (updatedCart.userId.isNotBlank()) {
                commerceRepository.saveUserCart(updatedCart)
            }
        }
    }

    fun removeFromCart(productId: String) {
        updateCartItemQuantity(productId, 0)
    }

    fun clearCart() {
        viewModelScope.launch {
            val uid = _userCart.value.userId
            val emptyCart = Cart(userId = uid)
            _userCart.value = emptyCart
            if (uid.isNotBlank()) {
                commerceRepository.clearUserCart(uid)
            }
            _userFeedbackMessage.value = "Cart cleared"
        }
    }

    fun checkoutOrder(
        customerName: String = "Jurgen Paul Westerveld",
        customerEmail: String = "westerveldjp@gmail.com",
        shippingAddress: String = "Keizersgracht 421, 1016 EK Amsterdam, Netherlands"
    ) {
        viewModelScope.launch {
            val cart = _userCart.value
            if (cart.items.isEmpty()) {
                _userFeedbackMessage.value = "Cannot checkout: Cart is empty"
                return@launch
            }
            completeCartOrderInternal(
                customerName = customerName,
                customerEmail = customerEmail,
                shippingAddress = shippingAddress,
                paymentMethodLabel = "Direct Store Checkout (Wero / SEPA Instant)",
                paymentTermsLabel = "Instant Checkout (SEPA/iDEAL)",
                transactionRefPrefix = "ORDER",
                stripePaymentIntentId = null
            )
        }
    }

    fun startCartStripePayment(
        customerName: String = "Jurgen Paul Westerveld",
        customerEmail: String = "westerveldjp@gmail.com",
        shippingAddress: String = "Keizersgracht 421, 1016 EK Amsterdam, Netherlands"
    ) {
        viewModelScope.launch {
            val cart = _userCart.value
            if (cart.items.isEmpty()) {
                _userFeedbackMessage.value = "Cannot pay with Stripe: Cart is empty"
                return@launch
            }
            if (_isProcessingStripeCheckout.value) return@launch

            val subtotal = cart.totalAmount
            val totalAmount = subtotal + (subtotal * 0.21)
            val orderPreviewRef = "ORD-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}"

            _isProcessingStripeCheckout.value = true
            val res = payoutLiveService.createCustomerPaymentIntent(
                userId = activeUserId(),
                amount = totalAmount,
                currency = "EUR",
                description = "Oistars Store Order $orderPreviewRef (${cart.itemCount} items)",
                customerEmail = customerEmail,
                orderId = orderPreviewRef
            )
            _isProcessingStripeCheckout.value = false

            res.onSuccess { intent ->
                val pubKey = intent.publishableKey ?: payoutLiveService.configuredPublishableKey()
                if (pubKey.isNullOrBlank()) {
                    _userFeedbackMessage.value =
                        "Stripe Publishable Key not configured. Add STRIPE_PUBLISHABLE_KEY in AI Studio Secrets."
                    return@onSuccess
                }
                runCatching { PaymentConfiguration.init(getApplication(), pubKey) }
                _activeStripePaymentSession.value = ActiveStripePaymentSession(
                    paymentIntentId = intent.paymentIntentId,
                    clientSecret = intent.clientSecret,
                    publishableKey = pubKey,
                    customerName = customerName,
                    customerEmail = customerEmail,
                    amount = intent.amount,
                    currency = intent.currency,
                    isLiveMode = intent.isLiveMode,
                    target = StripePaymentTarget.CartOrder(
                        customerName = customerName,
                        customerEmail = customerEmail,
                        shippingAddress = shippingAddress,
                        amountEur = totalAmount
                    )
                )
            }.onFailure { err ->
                _userFeedbackMessage.value =
                    "Stripe PaymentSheet setup failed: ${err.message ?: "Configure Stripe keys in AI Studio Secrets"}"
            }
        }
    }

    fun startInvoiceStripePayment(invoice: InvoiceEntity) {
        viewModelScope.launch {
            if (invoice.balanceDue <= 0.0) {
                _userFeedbackMessage.value = "Invoice ${invoice.id} is already paid."
                return@launch
            }
            if (_isProcessingStripeCheckout.value) return@launch

            _isProcessingStripeCheckout.value = true
            val res = payoutLiveService.createCustomerPaymentIntent(
                userId = activeUserId(),
                amount = invoice.balanceDue,
                currency = invoice.currency.ifBlank { "EUR" },
                description = "Oistars Invoice ${invoice.id} (${invoice.clientName})",
                customerEmail = invoice.clientEmail,
                invoiceId = invoice.id
            )
            _isProcessingStripeCheckout.value = false

            res.onSuccess { intent ->
                val pubKey = intent.publishableKey ?: payoutLiveService.configuredPublishableKey()
                if (pubKey.isNullOrBlank()) {
                    _userFeedbackMessage.value =
                        "Stripe Publishable Key not configured. Add STRIPE_PUBLISHABLE_KEY in AI Studio Secrets."
                    return@onSuccess
                }
                runCatching { PaymentConfiguration.init(getApplication(), pubKey) }
                _activeStripePaymentSession.value = ActiveStripePaymentSession(
                    paymentIntentId = intent.paymentIntentId,
                    clientSecret = intent.clientSecret,
                    publishableKey = pubKey,
                    customerName = invoice.clientName,
                    customerEmail = invoice.clientEmail,
                    amount = intent.amount,
                    currency = intent.currency,
                    isLiveMode = intent.isLiveMode,
                    target = StripePaymentTarget.InvoicePayment(
                        invoice = invoice,
                        amountDue = invoice.balanceDue
                    )
                )
            }.onFailure { err ->
                _userFeedbackMessage.value =
                    "Stripe Invoice Payment setup failed: ${err.message ?: "Configure Stripe keys in AI Studio Secrets"}"
            }
        }
    }

    fun handleStripePaymentCompleted(session: ActiveStripePaymentSession) {
        _activeStripePaymentSession.value = null
        viewModelScope.launch {
            val uid = activeUserId()
            val modeLabel = if (session.isLiveMode) "Live" else "Test"
            when (val target = session.target) {
                is StripePaymentTarget.CartOrder -> {
                    completeCartOrderInternal(
                        customerName = target.customerName,
                        customerEmail = target.customerEmail,
                        shippingAddress = target.shippingAddress,
                        paymentMethodLabel = "Stripe PaymentSheet ($modeLabel)",
                        paymentTermsLabel = "Stripe Card/Wallet ($modeLabel)",
                        transactionRefPrefix = session.paymentIntentId,
                        stripePaymentIntentId = session.paymentIntentId
                    )
                    payoutLiveService.recordCustomerStripePaymentWebhook(
                        userId = uid,
                        paymentIntentId = session.paymentIntentId,
                        amount = session.amount,
                        currency = session.currency,
                        reference = "Store Order (${target.customerName})"
                    )
                }

                is StripePaymentTarget.InvoicePayment -> {
                    repository.recordPayment(
                        invoice = target.invoice,
                        paymentAmount = target.amountDue,
                        paymentMethod = "Stripe PaymentSheet ($modeLabel)",
                        transactionRef = session.paymentIntentId,
                        notes = "Paid via Stripe PaymentSheet ($modeLabel) • ${session.paymentIntentId}"
                    )
                    payoutLiveService.recordCustomerStripePaymentWebhook(
                        userId = uid,
                        paymentIntentId = session.paymentIntentId,
                        amount = session.amount,
                        currency = session.currency,
                        reference = "Invoice ${target.invoice.id}"
                    )
                    _userFeedbackMessage.value =
                        "Stripe payment confirmed (€%.2f) for Invoice ${target.invoice.id} (${session.paymentIntentId})".format(target.amountDue)
                }
            }
        }
    }

    fun handleStripePaymentCanceled() {
        _activeStripePaymentSession.value = null
        _userFeedbackMessage.value = "Stripe payment canceled — no charge was made."
    }

    fun handleStripePaymentFailed(errorMessage: String) {
        _activeStripePaymentSession.value = null
        _userFeedbackMessage.value = "Stripe payment failed: $errorMessage"
    }

    private suspend fun completeCartOrderInternal(
        customerName: String,
        customerEmail: String,
        shippingAddress: String,
        paymentMethodLabel: String,
        paymentTermsLabel: String,
        transactionRefPrefix: String,
        stripePaymentIntentId: String?
    ) {
        val cart = _userCart.value
        if (cart.items.isEmpty()) return

        val orderId = "ORD-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}"
        val invoiceId = "INV-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}"
        val now = System.currentTimeMillis()

        val orderItems = cart.items.map {
            OrderItem(
                productId = it.productId,
                productName = it.productName,
                quantity = it.quantity,
                priceAtTime = it.priceAtTime
            )
        }

        val invoiceItems = cart.items.map {
            InvoiceItem(
                id = "ITEM-${it.productId}",
                description = "${it.productName} (${it.category})",
                quantity = it.quantity.toDouble(),
                unitPrice = it.priceAtTime,
                taxRate = 21.0
            )
        }

        val subtotal = invoiceItems.sumOf { it.subtotal }
        val taxTotal = invoiceItems.sumOf { it.taxAmount }
        val totalAmount = subtotal + taxTotal

        val newOrder = Order(
            id = orderId,
            clientID = cart.userId,
            productIDs = orderItems.map { it.productId },
            amount = totalAmount,
            status = "PAID",
            timestamp = now,
            invoiceId = invoiceId,
            shippingAddress = shippingAddress,
            customerEmail = customerEmail,
            customerName = customerName
        )

        orderRepository.insertOrder(newOrder, syncToCloud = authenticatedUidOrNull() != null)
        if (cart.userId.isNotBlank()) {
            commerceRepository.clearUserCart(cart.userId)
        }
        _userCart.value = Cart(userId = cart.userId)

        val autoInvoice = InvoiceEntity(
            id = invoiceId,
            clientId = "CLI-STORE-${orderId.takeLast(4)}",
            clientName = customerName,
            clientEmail = customerEmail,
            status = InvoiceStatus.PAID.name,
            issueDate = now,
            dueDate = now,
            currency = "EUR",
            itemsJson = InvoiceItemSerializer.toJson(invoiceItems),
            subtotal = subtotal,
            taxTotal = taxTotal,
            discountTotal = 0.0,
            totalAmount = totalAmount,
            amountPaid = totalAmount,
            paymentTerms = paymentTermsLabel,
            notes = if (stripePaymentIntentId != null) {
                "Paid via Stripe ($stripePaymentIntentId) for Store Order #$orderId ($shippingAddress)"
            } else {
                "Auto-generated from Store Order #$orderId ($shippingAddress)"
            },
            paidAt = now,
            createdAt = now
        )
        repository.saveInvoice(autoInvoice)

        val payment = PaymentEntity(
            id = "PAY-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}",
            invoiceId = invoiceId,
            clientName = customerName,
            amount = totalAmount,
            currency = "EUR",
            paymentMethod = paymentMethodLabel,
            transactionRef = stripePaymentIntentId ?: "$transactionRefPrefix-$orderId",
            paymentDate = now,
            notes = if (stripePaymentIntentId != null) {
                "Stripe PaymentSheet settlement for Order #$orderId"
            } else {
                "Real-time settlement for Order #$orderId"
            }
        )
        repository.savePayment(payment)

        _userFeedbackMessage.value = if (stripePaymentIntentId != null) {
            "Stripe payment confirmed ($stripePaymentIntentId)! Order #$orderId & Invoice #$invoiceId (€%.2f) paid".format(totalAmount)
        } else {
            "Order #$orderId placed! Auto-generated Invoice #$invoiceId (€%.2f) and credited to balance".format(totalAmount)
        }
    }

    fun generateAiInvoiceCommunication(
        clientName: String,
        invoiceId: String,
        amount: Double,
        currency: String = "EUR",
        dueDate: String = "Net 14 Days",
        tone: InvoiceCommunicationTone = InvoiceCommunicationTone.FRIENDLY_WELCOME,
        customInstructions: String = "",
        onResult: (InvoiceCommunicationResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isGeneratingAiCommunication.value = true
            val req = InvoiceCommunicationRequest(
                clientName = clientName,
                invoiceId = invoiceId,
                amount = amount,
                currency = currency,
                dueDate = dueDate,
                tone = tone,
                customInstructions = customInstructions
            )
            val result = aiBillingService.generateCommunication(req)
            _lastGeneratedAiCommunication.value = result
            _isGeneratingAiCommunication.value = false
            onResult(result)
        }
    }

    // --- Neural Trading & Banking Bot Actions ---

    fun switchTradingMode(mode: TradingMode) {
        viewModelScope.launch {
            val current = repository.getBotConfigOnce()
            repository.saveBotConfig(current.copy(activeMode = mode.label))
            _botStatusMessage.value = if (mode == TradingMode.PAPER) {
                "Switched to PAPER mode (simulated virtual balances)."
            } else {
                val readiness = neuralLiveReadiness.value
                if (readiness.canExecuteLive) {
                    "Switched to LIVE mode. All execution checks green."
                } else {
                    "Switched to LIVE mode (read-only until ready: ${readiness.missingRequirements.joinToString(", ")})."
                }
            }
        }
    }

    fun updateBotConfig(updated: BotConfigEntity) {
        viewModelScope.launch {
            val safe = updated.copy(
                id = "default",
                maxOrderAmount = updated.maxOrderAmount.coerceAtLeast(1.0),
                maxDailyLoss = updated.maxDailyLoss.coerceAtLeast(1.0),
                minConfidence = updated.minConfidence.coerceIn(0.50, 0.99),
                stopLossPercent = updated.stopLossPercent.coerceIn(0.1, 95.0),
                takeProfitPercent = updated.takeProfitPercent.coerceIn(0.1, 500.0)
            )
            repository.saveBotConfig(safe)
            NeuralSignalAlertScheduler.sync(getApplication(), safe.signalAlertsEnabled && safe.enabled && !safe.killSwitch)
            _botStatusMessage.value = "Bot config saved (${safe.symbol}, max ${"%.2f".format(safe.maxOrderAmount)}, conf ${(safe.minConfidence * 100).toInt()}%, SL ${"%.1f".format(safe.stopLossPercent)}%, TP ${"%.1f".format(safe.takeProfitPercent)}%)."
        }
    }

    fun applyStrategyPreset(preset: StrategyPreset) {
        viewModelScope.launch {
            val current = repository.getBotConfigOnce()
            val updated = current.copy(
                strategyPreset = preset.name,
                maxOrderAmount = preset.maxOrderAmount,
                maxDailyLoss = preset.maxDailyLoss,
                minConfidence = preset.minConfidence,
                stopLossPercent = preset.stopLossPercent,
                takeProfitPercent = preset.takeProfitPercent
            )
            repository.saveBotConfig(updated)
            _botStatusMessage.value = "${preset.label} preset applied (max ${"%.0f".format(preset.maxOrderAmount)}, loss ${"%.0f".format(preset.maxDailyLoss)}, conf ${(preset.minConfidence * 100).toInt()}%, SL ${"%.1f".format(preset.stopLossPercent)}%, TP ${"%.1f".format(preset.takeProfitPercent)}%)."
        }
    }

    fun checkStopLossTakeProfitTriggers() {
        viewModelScope.launch {
            val positions = repository.getAllBotPositionsOnce()
                .filter { it.mode.equals("PAPER", ignoreCase = true) && it.status.equals("OPEN", ignoreCase = true) }
            if (positions.isEmpty()) {
                _botStatusMessage.value = "No open PAPER positions to check for SL/TP triggers."
                return@launch
            }
            var closedCount = 0
            val nowBase = System.currentTimeMillis()
            positions.forEachIndexed { index, pos ->
                val markPrice = _marketPrices.value.priceForSymbol(pos.symbol)
                val trigger = RiskTargetsCalculator.evaluateTrigger(pos, markPrice) ?: return@forEachIndexed
                val realized = NeuralPnlCalculator.realizedPnlOnClose(pos, markPrice)
                val closeSide = if (pos.side.equals("BUY", ignoreCase = true)) "SELL" else "BUY"
                val closeOrderId = "${if (trigger == RiskTargetsCalculator.TRIGGER_STOP_LOSS) "SL" else "TP"}-${(nowBase + index) % 1_000_000}"
                val ok = repository.closePaperPositionAtomic(
                    position = pos,
                    exitPrice = markPrice,
                    realizedPnl = realized,
                    settlementOrder = BotOrderEntity(
                        id = closeOrderId,
                        mode = pos.mode,
                        symbol = pos.symbol,
                        side = closeSide,
                        qty = pos.qty,
                        price = markPrice,
                        notionalAmount = pos.notionalAmount,
                        status = if (trigger == RiskTargetsCalculator.TRIGGER_STOP_LOSS) "SL_CLOSED" else "TP_CLOSED",
                        signalConfidence = 1.0,
                        brokerOrderId = "paper-${closeOrderId.lowercase()}",
                        realizedPnl = realized,
                        createdAt = nowBase + index
                    )
                )
                if (ok) closedCount++
            }
            _botStatusMessage.value = if (closedCount > 0) {
                "Auto-closed $closedCount PAPER position(s) on SL/TP trigger."
            } else {
                "Checked ${positions.size} open PAPER position(s): no SL/TP triggers hit."
            }
        }
    }

    fun refreshMarketPrices() {
        if (_isRefreshingMarketPrices.value) return
        viewModelScope.launch {
            _isRefreshingMarketPrices.value = true
            try {
                val updated = MarketDataFeedService.fetchLatest(_marketPrices.value)
                _marketPrices.value = updated
                _botStatusMessage.value = updated.statusNote
            } finally {
                _isRefreshingMarketPrices.value = false
            }
        }
    }

    fun convertWalletFx(fromCurrency: String, toCurrency: String, amount: Double) {
        viewModelScope.launch {
            if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) {
                _botStatusMessage.value = "Enter a valid FX conversion amount."
                return@launch
            }
            val cfg = repository.getBotConfigOnce()
            val mode = TradingMode.fromString(cfg.activeMode)
            val converted = _marketPrices.value.convert(amount, fromCurrency, toCurrency)
            val ok = repository.convertWalletFxAtomic(
                mode = mode.label,
                fromCurrency = fromCurrency,
                toCurrency = toCurrency,
                fromAmount = amount,
                toAmount = converted
            )
            _botStatusMessage.value = if (ok) {
                "${mode.label} FX swapped: ${"%.2f".format(amount)} $fromCurrency → ${"%.2f".format(converted)} $toCurrency."
            } else {
                "Insufficient ${mode.label} $fromCurrency balance for FX swap."
            }
        }
    }

    fun submitKycOnboarding(request: KycSubmissionRequest) {
        viewModelScope.launch {
            val cfg = repository.getBotConfigOnce()
            val readiness = neuralLiveReadiness.value
            val token = fetchFirebaseIdTokenOrNull()
            val result = KycOnboardingService.submit(
                request = request,
                liveReadiness = readiness,
                authBearerToken = token
            )
            if (result.accepted) {
                repository.saveBotConfig(
                    cfg.copy(
                        kycStatus = result.newState.label,
                        kycLegalName = request.legalName.trim(),
                        kycCountryCode = request.countryCode.trim().uppercase(),
                        kycDocType = request.docType,
                        kycRefId = result.referenceId,
                        kycSubmittedAt = System.currentTimeMillis()
                    )
                )
            }
            _botStatusMessage.value = result.message
        }
    }

    fun closePaperPosition(position: BotPositionEntity) {
        viewModelScope.launch {
            if (!position.mode.equals("PAPER", ignoreCase = true)) {
                _botStatusMessage.value = "LIVE positions must be closed on your connected exchange backend."
                return@launch
            }
            val exitPrice = _marketPrices.value.priceForSymbol(position.symbol)
            val realized = NeuralPnlCalculator.realizedPnlOnClose(position, exitPrice)
            val closeSide = if (position.side.equals("BUY", ignoreCase = true)) "SELL" else "BUY"
            val closeOrderId = "CLS-${System.currentTimeMillis() % 1_000_000}"
            val ok = repository.closePaperPositionAtomic(
                position = position,
                exitPrice = exitPrice,
                realizedPnl = realized,
                settlementOrder = BotOrderEntity(
                    id = closeOrderId,
                    mode = position.mode,
                    symbol = position.symbol,
                    side = closeSide,
                    qty = position.qty,
                    price = exitPrice,
                    notionalAmount = position.notionalAmount,
                    status = "FILLED",
                    signalConfidence = 1.0,
                    brokerOrderId = "paper-${closeOrderId.lowercase()}",
                    realizedPnl = realized,
                    createdAt = System.currentTimeMillis()
                )
            )
            _botStatusMessage.value = if (ok) {
                val sign = if (realized >= 0.0) "+" else ""
                "Closed ${position.symbol} @ ${"%.2f".format(exitPrice)} (Realized P&L: $sign${"%.2f".format(realized)} ${position.quoteCurrency})."
            } else {
                "Position already closed."
            }
        }
    }

    private suspend fun fetchFirebaseIdTokenOrNull(): String? = runCatching {
        FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
    }.getOrNull()

    fun setBotKillSwitch(engaged: Boolean) {
        viewModelScope.launch {
            val current = repository.getBotConfigOnce()
            repository.saveBotConfig(
                current.copy(
                    killSwitch = engaged,
                    enabled = if (engaged) false else current.enabled
                )
            )
            if (engaged) NeuralSignalAlertScheduler.sync(getApplication(), false)
            _botStatusMessage.value = if (engaged) {
                "Emergency kill-switch ENGAGED. All trading halted immediately."
            } else {
                "Kill-switch released. Re-enable the bot when ready."
            }
        }
    }

    fun resetPaperWallets() {
        viewModelScope.launch {
            repository.resetPaperWallets()
            _botStatusMessage.value = "PAPER wallets reset to virtual starting balances and PAPER order/position logs cleared."
        }
    }

    fun fundTradingWallet(currency: String, amount: Double) {
        viewModelScope.launch {
            if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) {
                _botStatusMessage.value = "Enter a valid funding amount greater than zero."
                return@launch
            }
            val cfg = repository.getBotConfigOnce()
            val mode = TradingMode.fromString(cfg.activeMode)
            if (mode == TradingMode.PAPER) {
                val ok = repository.creditWallet(mode.label, currency, amount)
                _botStatusMessage.value = if (ok) {
                    "PAPER simulated deposit: +${"%.2f".format(amount)} $currency credited to virtual wallet."
                } else {
                    "Could not credit PAPER wallet."
                }
            } else {
                val readiness = neuralLiveReadiness.value
                if (!readiness.canExecuteLive) {
                    _botStatusMessage.value = "LIVE funding blocked: ${readiness.missingRequirements.joinToString(", ")}."
                } else {
                    _botStatusMessage.value = "Start a Stripe Checkout session from Invoices/Store to fund your LIVE $currency wallet via your authenticated backend."
                }
            }
        }
    }

    fun runNeuralSignalCycle() {
        if (_isRunningBotCycle.value) return
        viewModelScope.launch {
            _isRunningBotCycle.value = true
            try {
                val cfg = repository.getBotConfigOnce()
                val mode = TradingMode.fromString(cfg.activeMode)
                val pair = NeuralMarketPair.forSymbol(cfg.symbol)
                val livePrice = _marketPrices.value.priceForSymbol(pair.symbol)
                val signal = LocalNeuralSignalService.predict(pair.symbol, latestPrice = livePrice)
                val orderNotional = cfg.maxOrderAmount.coerceAtLeast(1.0)
                val wallet = repository.getWallet(mode.label, pair.quoteCurrency)
                val available = wallet?.availableBalance ?: 0.0
                val readiness = neuralLiveReadiness.value
                val pnlToday = NeuralPnlCalculator.summarize(
                    mode = mode,
                    positions = repository.getAllBotPositionsOnce(),
                    marketPrices = _marketPrices.value
                )

                val decision = BotRiskEvaluator.evaluate(
                    config = cfg,
                    signal = signal,
                    orderAmount = orderNotional,
                    dailyLossSoFar = pnlToday.dailyLossUsed,
                    walletAvailableBalance = available,
                    liveReadiness = readiness
                )
                if (!decision.allowed) {
                    _botStatusMessage.value = "${signal.side} ${signal.symbol} (${(signal.confidence * 100).toInt()}%) blocked: ${decision.reason}"
                    return@launch
                }

                val qty = (orderNotional / signal.suggestedPrice).coerceAtLeast(0.00001)
                val now = System.currentTimeMillis()
                val orderId = "BOT-${now % 1_000_000}"

                if (mode == TradingMode.PAPER) {
                    val locked = repository.debitWalletAtomic(mode.label, pair.quoteCurrency, orderNotional)
                    if (!locked) {
                        _botStatusMessage.value = "Insufficient ${mode.label} ${pair.quoteCurrency} balance for ${"%.2f".format(orderNotional)} order."
                        return@launch
                    }
                    val order = BotOrderEntity(
                        id = orderId,
                        mode = mode.label,
                        symbol = signal.symbol,
                        side = signal.side,
                        qty = qty,
                        price = signal.suggestedPrice,
                        notionalAmount = orderNotional,
                        status = "FILLED",
                        signalConfidence = signal.confidence,
                        brokerOrderId = "paper-${orderId.lowercase()}",
                        createdAt = now
                    )
                    repository.saveBotOrder(order)
                    val slPrice = RiskTargetsCalculator.stopLossPrice(signal.suggestedPrice, signal.side, cfg.stopLossPercent)
                    val tpPrice = RiskTargetsCalculator.takeProfitPrice(signal.suggestedPrice, signal.side, cfg.takeProfitPercent)
                    repository.saveBotPosition(
                        BotPositionEntity(
                            id = "POS-${now % 1_000_000}",
                            mode = mode.label,
                            symbol = signal.symbol,
                            side = signal.side,
                            qty = qty,
                            entryPrice = signal.suggestedPrice,
                            notionalAmount = orderNotional,
                            quoteCurrency = pair.quoteCurrency,
                            status = "OPEN",
                            openedAt = now,
                            stopLossPrice = slPrice,
                            takeProfitPrice = tpPrice
                        )
                    )
                    _botStatusMessage.value = "PAPER ${signal.side} ${signal.symbol} filled & position opened (${(signal.confidence * 100).toInt()}% conf, ${"%.2f".format(orderNotional)} ${pair.quoteCurrency})."
                } else {
                    val locked = repository.lockWalletFundsAtomic(mode.label, pair.quoteCurrency, orderNotional)
                    if (!locked) {
                        _botStatusMessage.value = "Insufficient LIVE ${pair.quoteCurrency} balance to lock for order."
                        return@launch
                    }
                    val result = LiveExchangeOrderAdapter.submitOrder(
                        signal = signal,
                        qty = qty,
                        notionalAmount = orderNotional,
                        idempotencyKey = java.util.UUID.randomUUID().toString(),
                        liveReadiness = readiness,
                        authBearerToken = fetchFirebaseIdTokenOrNull()
                    )
                    if (result.success) {
                        repository.saveBotOrder(
                            BotOrderEntity(
                                id = orderId,
                                mode = mode.label,
                                symbol = signal.symbol,
                                side = signal.side,
                                qty = qty,
                                price = signal.suggestedPrice,
                                notionalAmount = orderNotional,
                                status = result.status,
                                signalConfidence = signal.confidence,
                                brokerOrderId = result.brokerOrderId.orEmpty(),
                                createdAt = now
                            )
                        )
                    } else {
                        repository.releaseLockedFundsAtomic(mode.label, pair.quoteCurrency, orderNotional)
                    }
                    _botStatusMessage.value = result.message
                }
            } finally {
                _isRunningBotCycle.value = false
            }
        }
    }

    fun sendGlobalWisePayout(corridor: WiseCorridor, amount: Double, recipientId: String) {
        viewModelScope.launch {
            if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) {
                _botStatusMessage.value = "Enter a valid Wise payout amount greater than zero."
                return@launch
            }
            val cfg = repository.getBotConfigOnce()
            val mode = TradingMode.fromString(cfg.activeMode)
            val walletCurrency = if (corridor.currency in listOf("EUR", "GBP", "USD", "USDC")) corridor.currency else "EUR"
            val readiness = neuralLiveReadiness.value

            if (mode == TradingMode.LIVE && !readiness.canExecuteLive) {
                _botStatusMessage.value = "LIVE Wise payout blocked: ${readiness.missingRequirements.joinToString(", ")}."
                return@launch
            }
            recordPayoutRiskAlertsIfTriggered(amount = amount, currency = corridor.currency, now = System.currentTimeMillis(), destinationRef = recipientId.trim().takeLast(6))

            val locked = repository.lockWalletFundsAtomic(mode.label, walletCurrency, amount)
            if (!locked) {
                _botStatusMessage.value = "Insufficient ${mode.label} $walletCurrency balance to lock ${"%.2f".format(amount)}."
                return@launch
            }

            val result = WiseGlobalPayoutAdapter.dispatchPayout(
                mode = mode,
                corridor = corridor,
                amount = amount,
                recipientId = recipientId,
                reference = "Oistars Billings ${corridor.currency} Payout",
                liveReadiness = readiness,
                authBearerToken = fetchFirebaseIdTokenOrNull()
            )

            if (result.success) {
                if (mode == TradingMode.PAPER) {
                    repository.consumeLockedFundsAtomic(mode.label, walletCurrency, amount)
                }
                repository.savePayout(
                    PayoutEntity(
                        id = "WISE-${System.currentTimeMillis() % 1_000_000}",
                        ownerId = activeUserId(),
                        ownerName = _businessProfile.value.billingOwnerName,
                        amount = amount,
                        currency = corridor.currency,
                        fee = 0.0,
                        netAmount = amount,
                        status = result.status,
                        destinationBank = "Wise (${corridor.railName})",
                        destinationIban = recipientId.trim(),
                        destinationBic = "",
                        payoutSpeed = PayoutSpeed.STANDARD.name,
                        reference = "Global Wise Payout (${mode.label})",
                        completedAt = null,
                        notes = result.message,
                        providerRail = if (mode == TradingMode.PAPER) "PAPER_WISE" else "WISE"
                    )
                )
            } else {
                repository.releaseLockedFundsAtomic(mode.label, walletCurrency, amount)
            }
            _botStatusMessage.value = result.message
        }
    }
}
