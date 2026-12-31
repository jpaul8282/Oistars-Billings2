package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.ViewInAr
import com.example.data.service.TradingMode
import com.example.ui.screens.NeuralTradingBankingScreen
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import java.util.Locale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.BusinessProfileStore
import com.example.data.local.ClientEntity
import com.example.data.local.SecureFieldCipher
import com.example.data.security.AegisIdentityManager
import com.example.ui.screens.AccountSettingsScreen
import com.example.ui.screens.ClientDetailModal
import com.example.ui.screens.ClientsScreen
import com.example.ui.screens.CreateInvoiceSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InvoicesScreen
import com.example.ui.screens.OwnerPayoutScreen
import com.example.ui.screens.SecurityOperationsScreen
import com.example.ui.screens.SpatialOverviewScreen
import com.example.ui.screens.StoreCatalogScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.spatial.ProvideSpatialState
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.viewmodel.ActiveStripePaymentSession
import com.example.ui.viewmodel.BillingViewModel
import com.example.util.AegisAuditPdfExporter
import com.example.util.BillingReminderScheduler
import com.example.util.BiometricAuthHelper
import com.example.util.BiometricAvailability
import com.example.util.OverdueReminderNotifier
import com.oistars.billings.R
import com.stripe.android.PaymentConfiguration
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

enum class NavigationDestination(val title: String, @param:StringRes val titleRes: Int, val icon: ImageVector, val tag: String) {
    DASHBOARD("Home", R.string.nav_dashboard, Icons.Default.Dashboard, "nav_dashboard"),
    INVOICES("Invoices", R.string.nav_invoices, Icons.Default.Receipt, "nav_invoices"),
    STORE("Store", R.string.nav_store, Icons.Default.Storefront, "nav_store"),
    CLIENTS("Clients", R.string.nav_clients, Icons.Default.Business, "nav_clients"),
    PAYOUTS("Payouts", R.string.nav_payouts, Icons.Default.Payments, "nav_payouts"),
    SUBSCRIPTIONS("Retainers", R.string.nav_subscriptions, Icons.Default.Autorenew, "nav_subscriptions"),
    SETTINGS("Settings", R.string.nav_settings, Icons.Default.Settings, "nav_settings")
}

class MainActivity : FragmentActivity() {
    private var paymentSheet: PaymentSheet? = null
    private var activeResultHandler: ((PaymentSheetResult) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        paymentSheet = PaymentSheet.Builder { result ->
            activeResultHandler?.invoke(result)
        }.build(this)

        val profileStore = BusinessProfileStore(applicationContext)
        val initialProfile = profileStore.load()
        val initialDarkTheme = initialProfile.isDarkTheme
        val initialAppLanguage = initialProfile.appLanguage
        val initialSpatialEnabled = initialProfile.spatialEnabled
        val initialSpatialIntensity = initialProfile.spatialIntensity
        val initialSpatialAmbientGrid = initialProfile.spatialAmbientGrid

        BillingReminderScheduler.scheduleDaily(applicationContext)

        enableEdgeToEdge()
        setContent {
            var isDarkTheme by remember { mutableStateOf(initialDarkTheme) }
            var appLanguage by remember { mutableStateOf(initialAppLanguage) }
            var spatialEnabled by remember { mutableStateOf(initialSpatialEnabled) }
            var spatialIntensity by remember { mutableStateOf(initialSpatialIntensity) }
            var spatialAmbientGrid by remember { mutableStateOf(initialSpatialAmbientGrid) }

            val baseContext = LocalContext.current
            val baseConfig = LocalConfiguration.current
            val (localizedConfig, localizedContext) = remember(appLanguage, baseConfig) {
                val targetLocale = when (appLanguage.lowercase()) {
                    "nl" -> Locale.forLanguageTag("nl-NL")
                    "en" -> Locale.US
                    else -> Locale.getDefault()
                }
                val configCopy = Configuration(baseConfig).apply {
                    setLocale(targetLocale)
                }
                val resContext = baseContext.createConfigurationContext(configCopy)
                val ctxCopy = object : android.content.ContextWrapper(baseContext) {
                    override fun getResources() = resContext.resources
                    override fun getAssets() = resContext.assets
                }
                configCopy to ctxCopy
            }

            CompositionLocalProvider(
                LocalConfiguration provides localizedConfig,
                LocalContext provides localizedContext
            ) {
                MyApplicationTheme(darkTheme = isDarkTheme) {
                    ProvideSpatialState(
                        enabled = spatialEnabled,
                        intensity = spatialIntensity,
                        ambientGridEnabled = spatialAmbientGrid
                    ) {
                    AuthGatedBillingRoot(
                        isDarkTheme = isDarkTheme,
                        onToggleDarkTheme = { enabled ->
                            isDarkTheme = enabled
                            profileStore.setDarkTheme(enabled)
                        },
                        appLanguage = appLanguage,
                        onSelectLanguage = { lang ->
                            appLanguage = lang
                            profileStore.setAppLanguage(lang)
                        },
                        spatialEnabled = spatialEnabled,
                        spatialIntensity = spatialIntensity,
                        spatialAmbientGrid = spatialAmbientGrid,
                        onToggleSpatialEnabled = { enabled ->
                            spatialEnabled = enabled
                            profileStore.setSpatialEnabled(enabled)
                        },
                        onChangeSpatialIntensity = { value ->
                            spatialIntensity = value
                            profileStore.setSpatialIntensity(value)
                        },
                        onToggleAmbientGrid = { enabled ->
                            spatialAmbientGrid = enabled
                            profileStore.setSpatialAmbientGrid(enabled)
                        },
                    onPresentStripePaymentSheet = { session, onResult ->
                        activeResultHandler = onResult
                        PaymentConfiguration.init(applicationContext, session.publishableKey)
                        val config = PaymentSheet.Configuration.Builder("Oistars Billings")
                            .defaultBillingDetails(
                                PaymentSheet.BillingDetails(
                                    name = session.customerName,
                                    email = session.customerEmail.ifBlank { null }
                                )
                            )
                            .allowsDelayedPaymentMethods(true)
                            .build()
                        paymentSheet?.presentWithPaymentIntent(
                            paymentIntentClientSecret = session.clientSecret,
                            configuration = config
                        )
                    }
                    )
                    }
                }
            }
        }
    }
}

@Composable
fun AuthGatedBillingRoot(
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    appLanguage: String = "system",
    onSelectLanguage: (String) -> Unit = {},
    spatialEnabled: Boolean = true,
    spatialIntensity: Float = 0.7f,
    spatialAmbientGrid: Boolean = true,
    onToggleSpatialEnabled: (Boolean) -> Unit = {},
    onChangeSpatialIntensity: (Float) -> Unit = {},
    onToggleAmbientGrid: (Boolean) -> Unit = {},
    onPresentStripePaymentSheet: ((ActiveStripePaymentSession, (PaymentSheetResult) -> Unit) -> Unit)? = null
) {
    val localUserId = "jurgen-westerveld"
    key(localUserId) {
        val userViewModel: BillingViewModel = viewModel(key = localUserId)
        val profile by userViewModel.businessProfile.collectAsStateWithLifecycle()
        MainBillingApp(
            currentUserId = localUserId,
            initialUserEmail = profile.billingOwnerEmail,
            initialUserName = profile.billingOwnerName,
            isDarkTheme = isDarkTheme,
            onToggleDarkTheme = onToggleDarkTheme,
            appLanguage = appLanguage,
            onSelectLanguage = onSelectLanguage,
            spatialEnabled = spatialEnabled,
            spatialIntensity = spatialIntensity,
            spatialAmbientGrid = spatialAmbientGrid,
            onToggleSpatialEnabled = onToggleSpatialEnabled,
            onChangeSpatialIntensity = onChangeSpatialIntensity,
            onToggleAmbientGrid = onToggleAmbientGrid,
            onSignOut = {},
            viewModel = userViewModel,
            onPresentStripePaymentSheet = onPresentStripePaymentSheet
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainBillingApp(
    currentUserId: String,
    initialUserEmail: String = "westerveldjp@gmail.com",
    initialUserName: String = "Jurgen Paul Westerveld",
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    appLanguage: String = "system",
    onSelectLanguage: (String) -> Unit = {},
    spatialEnabled: Boolean = true,
    spatialIntensity: Float = 0.7f,
    spatialAmbientGrid: Boolean = true,
    onToggleSpatialEnabled: (Boolean) -> Unit = {},
    onChangeSpatialIntensity: (Float) -> Unit = {},
    onToggleAmbientGrid: (Boolean) -> Unit = {},
    onSignOut: () -> Unit = {},
    viewModel: BillingViewModel = viewModel(),
    onPresentStripePaymentSheet: ((ActiveStripePaymentSession, (PaymentSheetResult) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = remember(context) {
        var ctx: android.content.Context? = context
        while (ctx is android.content.ContextWrapper && ctx !is FragmentActivity) {
            ctx = ctx.baseContext
        }
        ctx as? FragmentActivity
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    var syncStatusMessage by remember { mutableStateOf<String?>(null) }
    var isClientCloudSyncing by remember { mutableStateOf(false) }

    val businessProfile by viewModel.businessProfile.collectAsStateWithLifecycle()
    val aegisManager = remember(context) { AegisIdentityManager(context) }
    val aegisState by aegisManager.state.collectAsStateWithLifecycle()

    var userEmail by remember(currentUserId, businessProfile.billingOwnerEmail) {
        mutableStateOf(businessProfile.billingOwnerEmail.ifBlank { initialUserEmail })
    }
    var userName by remember(currentUserId, businessProfile.billingOwnerName) {
        mutableStateOf(businessProfile.billingOwnerName.ifBlank { initialUserName })
    }

    LaunchedEffect(currentUserId) {
        aegisManager.authenticateSession(currentUserId, userName)
    }

    var isAppLocked by remember(currentUserId) { mutableStateOf(businessProfile.biometricLock) }
    var lockErrorMessage by remember { mutableStateOf<String?>(null) }
    var wasStopped by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, businessProfile.biometricLock) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> wasStopped = true
                Lifecycle.Event.ON_START -> {
                    if (wasStopped && businessProfile.biometricLock) {
                        isAppLocked = true
                    }
                    wasStopped = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestBiometricUnlock() {
        val host = activity
        if (host == null) {
            isAppLocked = false
            return
        }
        val availability = BiometricAuthHelper.checkAvailability(host)
        if (availability != BiometricAvailability.AVAILABLE) {
            lockErrorMessage = if (availability == BiometricAvailability.NONE_ENROLLED) {
                "No biometric or device PIN enrolled. Add one in Android Settings or sign out."
            } else {
                "Biometric hardware unavailable on this device."
            }
            return
        }
        lockErrorMessage = null
        BiometricAuthHelper.authenticate(
            activity = host,
            title = "Unlock Oistars Billings",
            subtitle = "Confirm identity to view billing, payouts, and client records",
            onSuccess = {
                isAppLocked = false
                lockErrorMessage = null
                aegisManager.verifySessionChallenge(currentUserId, "Biometric App Unlock")
            },
            onError = { msg -> lockErrorMessage = msg }
        )
    }

    LaunchedEffect(isAppLocked) {
        if (isAppLocked && activity != null) {
            requestBiometricUnlock()
        }
    }

    var currentDestination by remember { mutableStateOf(NavigationDestination.DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Observe ViewModel Streams
    val metrics by viewModel.financialMetrics.collectAsStateWithLifecycle()
    val invoices by viewModel.allInvoices.collectAsStateWithLifecycle()
    val expenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val clients by viewModel.allClients.collectAsStateWithLifecycle()
    val subscriptions by viewModel.allSubscriptions.collectAsStateWithLifecycle()
    val invoiceFilter by viewModel.invoiceStatusFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val userFeedbackMessage by viewModel.userFeedbackMessage.collectAsStateWithLifecycle()
    val payouts by viewModel.allPayouts.collectAsStateWithLifecycle()
    val payoutMetrics by viewModel.ownerPayoutMetrics.collectAsStateWithLifecycle()
    val payoutGatewayStatus by viewModel.payoutGatewayStatus.collectAsStateWithLifecycle()
    val stripeBalanceState by viewModel.stripeBalanceState.collectAsStateWithLifecycle()
    val ingAccountState by viewModel.ingAccountState.collectAsStateWithLifecycle()
    val payoutModeReadiness by viewModel.payoutModeReadiness.collectAsStateWithLifecycle()
    val settlementWebhooks by viewModel.settlementWebhooks.collectAsStateWithLifecycle()
    val autoPayoutRules by viewModel.autoPayoutRules.collectAsStateWithLifecycle()
    val isPayoutSyncing by viewModel.isPayoutSyncing.collectAsStateWithLifecycle()

    val securityThreats by viewModel.securityThreats.collectAsStateWithLifecycle()
    val firewallRules by viewModel.firewallRules.collectAsStateWithLifecycle()
    val securityAuditLogs by viewModel.securityAuditLogs.collectAsStateWithLifecycle()
    val containmentPolicy by viewModel.containmentPolicy.collectAsStateWithLifecycle()
    val isScanningSecurity by viewModel.isScanningSecurity.collectAsStateWithLifecycle()
    val securityPostureMetrics by viewModel.securityPostureMetrics.collectAsStateWithLifecycle()

    val products by viewModel.allProducts.collectAsStateWithLifecycle()
    val cart by viewModel.userCart.collectAsStateWithLifecycle()
    val orders by viewModel.userOrders.collectAsStateWithLifecycle()
    val realtimeOrderAlert by viewModel.realtimeOrderAlert.collectAsStateWithLifecycle()
    val stripePublishableState by viewModel.stripePublishableState.collectAsStateWithLifecycle()
    val isProcessingStripeCheckout by viewModel.isProcessingStripeCheckout.collectAsStateWithLifecycle()
    val activeStripePaymentSession by viewModel.activeStripePaymentSession.collectAsStateWithLifecycle()

    val tradingWallets by viewModel.tradingWallets.collectAsStateWithLifecycle()
    val botConfig by viewModel.botConfig.collectAsStateWithLifecycle()
    val botOrders by viewModel.botOrders.collectAsStateWithLifecycle()
    val botPositions by viewModel.botPositions.collectAsStateWithLifecycle()
    val neuralPnlSummary by viewModel.neuralPnlSummary.collectAsStateWithLifecycle()
    val marketPrices by viewModel.marketPrices.collectAsStateWithLifecycle()
    val isRefreshingMarketPrices by viewModel.isRefreshingMarketPrices.collectAsStateWithLifecycle()
    val neuralLiveReadiness by viewModel.neuralLiveReadiness.collectAsStateWithLifecycle()
    val isRunningBotCycle by viewModel.isRunningBotCycle.collectAsStateWithLifecycle()
    val botStatusMessage by viewModel.botStatusMessage.collectAsStateWithLifecycle()

    var showSecurityCenter by remember { mutableStateOf(false) }
    var showSpatialStudio by remember { mutableStateOf(false) }
    var showNeuralBotStudio by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val sent = OverdueReminderNotifier.notifyOverdueIfNeeded(context, invoices, forceNotify = true)
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    if (sent) context.getString(R.string.overdue_reminder_sent)
                    else context.getString(R.string.overdue_reminder_none)
                )
            }
        } else {
            coroutineScope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.overdue_reminder_permission_denied))
            }
        }
    }

    LaunchedEffect(invoices, subscriptions) {
        OverdueReminderNotifier.ensureChannel(context)
        OverdueReminderNotifier.notifyOverdueIfNeeded(context, invoices, forceNotify = false)
        OverdueReminderNotifier.notifyDueRetainersIfNeeded(context, subscriptions, forceNotify = false)
    }

    val triggerOverdueReminder: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !OverdueReminderNotifier.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val sent = OverdueReminderNotifier.notifyOverdueIfNeeded(context, invoices, forceNotify = true)
            coroutineScope.launch {
                snackbarHostState.showSnackbar(
                    if (sent) context.getString(R.string.overdue_reminder_sent)
                    else context.getString(R.string.overdue_reminder_none)
                )
            }
        }
    }

    LaunchedEffect(activeStripePaymentSession?.clientSecret) {
        val session = activeStripePaymentSession ?: return@LaunchedEffect
        val launcher = onPresentStripePaymentSheet
        if (launcher == null) {
            viewModel.handleStripePaymentFailed("PaymentSheet launcher is unavailable in this host.")
            return@LaunchedEffect
        }
        launcher(session) { result ->
            when (result) {
                is PaymentSheetResult.Completed -> viewModel.handleStripePaymentCompleted(session)
                is PaymentSheetResult.Canceled -> viewModel.handleStripePaymentCanceled()
                is PaymentSheetResult.Failed -> viewModel.handleStripePaymentFailed(
                    result.error.localizedMessage ?: "Payment confirmation failed"
                )
            }
        }
    }

    if (currentDestination != NavigationDestination.DASHBOARD && !showSecurityCenter && !showSpatialStudio && !showNeuralBotStudio) {
        BackHandler {
            currentDestination = NavigationDestination.DASHBOARD
        }
    }

    // Create Invoice Sheet State triggered from Clients or Dashboard
    var clientForNewInvoice by remember { mutableStateOf<ClientEntity?>(null) }
    var showCreateInvoiceSheet by remember { mutableStateOf(false) }
    var selectedClientForDetail by remember { mutableStateOf<ClientEntity?>(null) }

    // Feedback Toast Snackbar
    LaunchedEffect(userFeedbackMessage) {
        userFeedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }


    if (showSecurityCenter) {
        SecurityOperationsScreen(
            metrics = securityPostureMetrics,
            threats = securityThreats,
            firewallRules = firewallRules,
            auditLogs = securityAuditLogs,
            policy = containmentPolicy,
            isScanning = isScanningSecurity,
            operatorName = userName,
            onRunPerimeterScan = { viewModel.runSecurityPerimeterScan() },
            onAssessThreatWithAi = { viewModel.assessThreatWithAi(it) },
            onTriggerBreachProbe = { viewModel.triggerFirewallBreachProbe(it) },
            onApproveContainment = { threat ->
                val challengeOk = !aegisState.requireChallengeForSensitiveActions ||
                    aegisManager.verifySessionChallenge(currentUserId, "Approve Containment ${threat.id}").verified
                if (challengeOk) {
                    viewModel.approveThreatContainment(threat, operatorName = userName)
                    aegisManager.appendAuditBlock(currentUserId, "CONTAINMENT_APPROVED", "Approved containment for ${threat.id}")
                } else {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Aegis device key challenge failed; approval blocked.")
                    }
                }
            },
            onDismissThreat = { threat ->
                viewModel.dismissSecurityThreat(threat, operatorName = userName)
                aegisManager.appendAuditBlock(currentUserId, "THREAT_DISMISSED", "Dismissed threat ${threat.id}")
            },
            onUpdatePolicy = { policy ->
                val challengeOk = !aegisState.requireChallengeForSensitiveActions ||
                    aegisManager.verifySessionChallenge(currentUserId, "Update Containment Policy").verified
                if (challengeOk) {
                    viewModel.updateContainmentPolicy(policy, operatorName = userName)
                    aegisManager.appendAuditBlock(currentUserId, "CONTAINMENT_POLICY_UPDATED", "Updated SOC threshold to ${policy.autoContainRiskThreshold}")
                } else {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Aegis device key challenge failed; policy unchanged.")
                    }
                }
            },
            onBack = { showSecurityCenter = false },
            aegisState = aegisState,
            onAegisVerifyChallenge = {
                aegisManager.verifySessionChallenge(currentUserId, "Manual Device Verification")
            },
            onAegisRotateIdentity = {
                aegisManager.rotateDeviceIdentity(currentUserId, userName)
            },
            onAegisToggleStepUp = { enabled ->
                aegisManager.setRequireChallengeForSensitiveActions(currentUserId, enabled)
            },
            onAegisGenerateProof = { statement, claim ->
                aegisManager.generateZeroDisclosureProof(currentUserId, statement, claim)
            },
            onAegisVerifyMerkle = {
                aegisManager.verifyAuditChain(currentUserId)
            },
            onAegisSyncCloud = {
                coroutineScope.launch {
                    snackbarHostState.showSnackbar("Local mode active: Aegis Merkle audit chain is stored securely on this device.")
                }
            },
            onAegisExportAuditJson = {
                aegisManager.exportAuditChainJson(currentUserId)
            },
            onAegisExportAuditPdf = {
                AegisAuditPdfExporter.exportAndShareAuditPdf(
                    context = context,
                    state = aegisState,
                    operatorName = userName
                )
            },
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    if (showSpatialStudio) {
        SpatialOverviewScreen(
            metrics = metrics,
            invoices = invoices,
            clients = clients,
            ownerAvailableBalance = payoutMetrics.availableBalance,
            activeSecurityAlertsCount = securityPostureMetrics.activeThreatsCount,
            spatialEnabled = spatialEnabled,
            spatialIntensity = spatialIntensity,
            spatialAmbientGrid = spatialAmbientGrid,
            onToggleSpatialEnabled = { enabled ->
                onToggleSpatialEnabled(enabled)
                viewModel.setSpatialEnabledPreference(enabled)
            },
            onChangeSpatialIntensity = { value ->
                onChangeSpatialIntensity(value)
                viewModel.setSpatialIntensityPreference(value)
            },
            onToggleAmbientGrid = { enabled ->
                onToggleAmbientGrid(enabled)
                viewModel.setSpatialAmbientGridPreference(enabled)
            },
            onNavigateToInvoices = {
                showSpatialStudio = false
                currentDestination = NavigationDestination.INVOICES
            },
            onNavigateToClients = {
                showSpatialStudio = false
                currentDestination = NavigationDestination.CLIENTS
            },
            onNavigateToSecurityCenter = {
                showSpatialStudio = false
                showSecurityCenter = true
            },
            onBack = { showSpatialStudio = false },
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    if (showNeuralBotStudio) {
        LaunchedEffect(Unit) {
            viewModel.refreshMarketPrices()
        }
        NeuralTradingBankingScreen(
            config = botConfig,
            wallets = tradingWallets,
            orders = botOrders,
            positions = botPositions,
            pnlSummary = neuralPnlSummary,
            marketPrices = marketPrices,
            isRefreshingPrices = isRefreshingMarketPrices,
            liveReadiness = neuralLiveReadiness,
            isRunningCycle = isRunningBotCycle,
            statusMessage = botStatusMessage,
            onBack = { showNeuralBotStudio = false },
            onSwitchMode = { mode ->
                val challengeOk = mode != TradingMode.LIVE || !aegisState.requireChallengeForSensitiveActions ||
                    aegisManager.verifySessionChallenge(currentUserId, "Enter LIVE Neural Bot Mode").verified
                if (challengeOk) {
                    viewModel.switchTradingMode(mode)
                    aegisManager.appendAuditBlock(
                        userId = currentUserId,
                        action = "NEURAL_BOT_MODE_CHANGED",
                        summary = "Switched Neural Trading & Banking Bot to ${mode.label} mode"
                    )
                } else {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar("Aegis device key challenge failed; mode unchanged.")
                    }
                }
            },
            onUpdateConfig = { viewModel.updateBotConfig(it) },
            onKillSwitch = { engaged ->
                viewModel.setBotKillSwitch(engaged)
                aegisManager.appendAuditBlock(
                    userId = currentUserId,
                    action = if (engaged) "NEURAL_BOT_KILL_SWITCH_ON" else "NEURAL_BOT_KILL_SWITCH_OFF",
                    summary = if (engaged) "Engaged emergency kill-switch" else "Released emergency kill-switch"
                )
            },
            onRunCycle = { viewModel.runNeuralSignalCycle() },
            onClosePosition = { viewModel.closePaperPosition(it) },
            onRefreshPrices = { viewModel.refreshMarketPrices() },
            onConvertFx = { from, to, amt ->
                viewModel.convertWalletFx(from, to, amt)
                aegisManager.appendAuditBlock(
                    userId = currentUserId,
                    action = "WALLET_FX_CONVERSION",
                    summary = "Requested FX swap $amt $from -> $to (${botConfig.activeMode})"
                )
            },
            onSubmitKyc = { req ->
                viewModel.submitKycOnboarding(req)
                aegisManager.appendAuditBlock(
                    userId = currentUserId,
                    action = "KYC_SUBMITTED",
                    summary = "Submitted KYC onboarding (${req.countryCode}, ${req.docType})"
                )
            },
            onFundWallet = { currency, amount -> viewModel.fundTradingWallet(currency, amount) },
            onSendWisePayout = { corridor, amount, recipientId ->
                viewModel.sendGlobalWisePayout(corridor, amount, recipientId)
                aegisManager.appendAuditBlock(
                    userId = currentUserId,
                    action = "GLOBAL_WISE_PAYOUT_INITIATED",
                    summary = "Initiated ${corridor.currency} Wise payout of $amount (${botConfig.activeMode})"
                )
            },
            onResetPaperWallets = { viewModel.resetPaperWallets() },
            onApplyPreset = { viewModel.applyStrategyPreset(it) },
            onCheckSlTp = { viewModel.checkStopLossTakeProfitTriggers() }
        )
        return
    }

    if (isAppLocked && businessProfile.biometricLock) {
        BiometricLockOverlay(
            ownerName = businessProfile.billingOwnerName,
            aegisDid = aegisState.profile?.did,
            errorMessage = lockErrorMessage,
            onUnlock = { requestBiometricUnlock() }
        )
        return
    }

    val overdueCount = metrics.overdueInvoicesCount
    val activeSecurityAlerts = securityPostureMetrics.activeThreatsCount

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(OceanBlue),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Oistars Billings",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                        }
                    },
                actions = {
                    // Neural Trading & Banking Bot Shortcut
                    IconButton(
                        onClick = { showNeuralBotStudio = true },
                        modifier = Modifier.testTag("action_neural_bot_studio")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Psychology,
                            contentDescription = stringResource(R.string.neural_studio_title),
                            tint = if (botConfig.activeMode == "LIVE") StatusOverdue else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // 3D-Spatial Studio Shortcut
                    IconButton(
                        onClick = { showSpatialStudio = true },
                        modifier = Modifier.testTag("action_spatial_studio")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ViewInAr,
                            contentDescription = stringResource(R.string.spatial_studio_title),
                            tint = if (spatialEnabled) OceanBlue else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Security Operations & Threat Defense Shortcut
                    IconButton(
                        onClick = { showSecurityCenter = true },
                        modifier = Modifier.testTag("action_security_center")
                    ) {
                        if (activeSecurityAlerts > 0) {
                            BadgedBox(badge = {
                                Badge(containerColor = StatusOverdue) {
                                    Text("$activeSecurityAlerts", fontSize = 10.sp, color = Color.White)
                                }
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = "Security Operations Center",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Security Operations Center",
                                tint = OceanBlue
                            )
                        }
                    }

                    // Owner Payouts Shortcut
                    IconButton(
                        onClick = { currentDestination = NavigationDestination.PAYOUTS },
                        modifier = Modifier.testTag("action_owner_payouts")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Payments,
                            contentDescription = "Owner Payouts",
                            tint = if (currentDestination == NavigationDestination.PAYOUTS) OceanBlue else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Dark / Light Mode Toggle
                    IconButton(
                        onClick = { onToggleDarkTheme(!isDarkTheme) },
                        modifier = Modifier.testTag("action_toggle_theme")
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle Theme",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // User Profile / Settings Avatar Shortcut (48dp min touch target)
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .padding(end = 12.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable { currentDestination = NavigationDestination.SETTINGS },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = businessProfile.ownerInitials,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
            )
            }
        },
        bottomBar = {
            if (!useNavigationRail) {
            Column {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    modifier = Modifier.testTag("bottom_navigation_bar")
                ) {
                    NavigationDestination.entries.forEach { destination ->
                        val selected = currentDestination == destination

                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentDestination = destination },
                            icon = {
                                if (destination == NavigationDestination.INVOICES && overdueCount > 0) {
                                    BadgedBox(badge = {
                                        Badge(containerColor = StatusOverdue) {
                                            Text("$overdueCount", fontSize = 10.sp, color = Color.White)
                                        }
                                    }) {
                                        Icon(destination.icon, contentDescription = destination.title)
                                    }
                                } else if (destination == NavigationDestination.STORE && cart.itemCount > 0) {
                                    BadgedBox(badge = {
                                        Badge(containerColor = OceanBlue) {
                                            Text("${cart.itemCount}", fontSize = 10.sp, color = Color.White)
                                        }
                                    }) {
                                        Icon(destination.icon, contentDescription = destination.title)
                                    }
                                } else {
                                    Icon(destination.icon, contentDescription = destination.title)
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(destination.titleRes),
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = OceanBlue,
                                selectedTextColor = OceanBlue,
                                indicatorColor = OceanBlue.copy(alpha = 0.12f)
                            ),
                            modifier = Modifier.testTag(destination.tag)
                        )
                    }
                }
            }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useNavigationRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxHeight()
                        .testTag("adaptive_navigation_rail")
                ) {
                    NavigationDestination.entries.forEach { destination ->
                        val selected = currentDestination == destination
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentDestination = destination },
                            icon = {
                                if (destination == NavigationDestination.INVOICES && overdueCount > 0) {
                                    BadgedBox(badge = {
                                        Badge(containerColor = StatusOverdue) {
                                            Text("$overdueCount", fontSize = 10.sp, color = Color.White)
                                        }
                                    }) {
                                        Icon(destination.icon, contentDescription = destination.title)
                                    }
                                } else if (destination == NavigationDestination.STORE && cart.itemCount > 0) {
                                    BadgedBox(badge = {
                                        Badge(containerColor = OceanBlue) {
                                            Text("${cart.itemCount}", fontSize = 10.sp, color = Color.White)
                                        }
                                    }) {
                                        Icon(destination.icon, contentDescription = destination.title)
                                    }
                                } else {
                                    Icon(destination.icon, contentDescription = destination.title)
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(destination.titleRes),
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = OceanBlue,
                                selectedTextColor = OceanBlue,
                                indicatorColor = OceanBlue.copy(alpha = 0.12f)
                            ),
                            modifier = Modifier.testTag("${destination.tag}_rail")
                        )
                    }
                }
                VerticalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                )
            }
        Crossfade(
            targetState = currentDestination,
            modifier = Modifier.weight(1f),
            label = "ScreenTransition"
        ) { destination ->
            when (destination) {
                NavigationDestination.DASHBOARD -> {
                    DashboardScreen(
                        metrics = metrics,
                        recentInvoices = invoices,
                        activeSubscriptions = subscriptions,
                        clients = clients,
                        orders = orders,
                        realtimeOrderAlert = realtimeOrderAlert,
                        onDismissOrderAlert = { viewModel.dismissOrderAlert() },
                        onNavigateToInvoices = { currentDestination = NavigationDestination.INVOICES },
                        onNavigateToClients = { currentDestination = NavigationDestination.CLIENTS },
                        onNavigateToSubscriptions = { currentDestination = NavigationDestination.SUBSCRIPTIONS },
                        onNavigateToPayouts = { currentDestination = NavigationDestination.PAYOUTS },
                        onNavigateToStore = { currentDestination = NavigationDestination.STORE },
                        ownerAvailableBalance = payoutMetrics.availableBalance,
                        onMarkAsPaid = { viewModel.markInvoiceAsPaid(it) },
                        onRecordPayment = { inv, amt, method, ref, notes ->
                            viewModel.recordInvoicePayment(inv, amt, method, ref, notes)
                        },
                        onDeleteInvoice = { viewModel.deleteInvoice(it) },
                        onGenerateFromSubscription = { viewModel.generateInvoiceFromSubscription(it) },
                        onSaveInvoice = { clientId, clientName, clientEmail, items, paymentTerms, notes, status, currency ->
                            viewModel.saveInvoice(
                                id = null,
                                clientId = clientId,
                                clientName = clientName,
                                clientEmail = clientEmail,
                                items = items,
                                paymentTerms = paymentTerms,
                                notes = notes,
                                status = status,
                                currency = currency
                            )
                        },
                        stripePublishableState = stripePublishableState,
                        onPayInvoiceWithStripe = { viewModel.startInvoiceStripePayment(it) },
                        businessProfile = businessProfile,
                        payouts = payouts,
                        expenses = expenses,
                        onConvertQuoteToInvoice = { viewModel.convertQuoteToInvoice(it) },
                        onDuplicateInvoice = { viewModel.duplicateInvoice(it) },
                        onCreateCreditNote = { viewModel.createCreditNoteForInvoice(it) },
                        onOpenSpatialStudio = { showSpatialStudio = true },
                        onOpenNeuralBot = { showNeuralBotStudio = true }
                    )
                }

                NavigationDestination.INVOICES -> {
                    InvoicesScreen(
                        invoices = invoices,
                        clients = clients,
                        selectedFilter = invoiceFilter,
                        searchQuery = searchQuery,
                        onFilterChange = { viewModel.setInvoiceStatusFilter(it) },
                        onSearchChange = { viewModel.setSearchQuery(it) },
                        onMarkAsPaid = { viewModel.markInvoiceAsPaid(it) },
                        onRecordPayment = { inv, amt, method, ref, notes ->
                            viewModel.recordInvoicePayment(inv, amt, method, ref, notes)
                        },
                        onDeleteInvoice = { viewModel.deleteInvoice(it) },
                        onSaveInvoice = { clientId, clientName, clientEmail, items, paymentTerms, notes, status, currency ->
                            viewModel.saveInvoice(
                                id = null,
                                clientId = clientId,
                                clientName = clientName,
                                clientEmail = clientEmail,
                                items = items,
                                paymentTerms = paymentTerms,
                                notes = notes,
                                status = status,
                                currency = currency
                            )
                        },
                        expenses = expenses,
                        onSaveExpense = { viewModel.saveExpense(it) },
                        onDeleteExpense = { viewModel.deleteExpense(it) },
                        stripePublishableState = stripePublishableState,
                        onPayWithStripe = { viewModel.startInvoiceStripePayment(it) },
                        businessProfile = businessProfile,
                        onSendOverdueReminder = triggerOverdueReminder,
                        onConvertQuoteToInvoice = { viewModel.convertQuoteToInvoice(it) },
                        onDuplicateInvoice = { viewModel.duplicateInvoice(it) },
                        onCreateCreditNote = { viewModel.createCreditNoteForInvoice(it) }
                    )
                }

                NavigationDestination.STORE -> {
                    StoreCatalogScreen(
                        products = products,
                        cart = cart,
                        orders = orders,
                        onAddToCart = { viewModel.addToCart(it) },
                        onUpdateQuantity = { pid, qty -> viewModel.updateCartItemQuantity(pid, qty) },
                        onRemoveFromCart = { viewModel.removeFromCart(it) },
                        onClearCart = { viewModel.clearCart() },
                        onCheckout = { name, email, addr -> viewModel.checkoutOrder(name, email, addr) },
                        modifier = Modifier.fillMaxSize(),
                        stripePublishableState = stripePublishableState,
                        isProcessingStripeCheckout = isProcessingStripeCheckout,
                        onPayWithStripe = { name, email, addr ->
                            viewModel.startCartStripePayment(name, email, addr)
                        }
                    )
                }

                NavigationDestination.CLIENTS -> {
                    ClientsScreen(
                        clients = clients,
                        invoices = invoices,
                        onSaveClient = { id, name, contact, email, phone, tax, address, country, currency, terms, notes ->
                            viewModel.saveClient(id, name, contact, email, phone, tax, address, country, currency, terms, notes)
                        },
                        onDeleteClient = { client ->
                            val performDeleteWithAegis: () -> Unit = {
                                val challengeOk = !aegisState.requireChallengeForSensitiveActions ||
                                    aegisManager.verifySessionChallenge(currentUserId, "Delete Client ${client.id}").verified
                                if (challengeOk) {
                                    viewModel.deleteClient(client)
                                    aegisManager.appendAuditBlock(currentUserId, "CLIENT_DELETED", "Deleted client ${client.id}")
                                } else {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Aegis device key challenge failed; client deletion blocked.")
                                    }
                                }
                            }
                            val host = activity
                            if (businessProfile.biometricLock && host != null &&
                                BiometricAuthHelper.checkAvailability(host) == BiometricAvailability.AVAILABLE
                            ) {
                                BiometricAuthHelper.authenticate(
                                    activity = host,
                                    title = "Confirm Delete Client",
                                    subtitle = "Authenticate to delete ${client.name}",
                                    onSuccess = performDeleteWithAegis,
                                    onError = { msg ->
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("Deletion cancelled: $msg")
                                        }
                                    }
                                )
                            } else {
                                performDeleteWithAegis()
                            }
                        },
                        onCreateInvoiceForClient = { client ->
                            clientForNewInvoice = client
                            showCreateInvoiceSheet = true
                        },
                        onSyncCloudClients = {
                            syncStatusMessage = "Saved locally on this device (Google Sign-In removed)."
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Cloud sync requires sign-in. Client records are saved locally.")
                            }
                        },
                        cloudSyncStatusMessage = syncStatusMessage,
                        isCloudSyncing = isClientCloudSyncing,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                NavigationDestination.PAYOUTS -> {
                    OwnerPayoutScreen(
                        metrics = payoutMetrics,
                        payouts = payouts,
                        orders = orders,
                        invoices = invoices,
                        gatewayStatus = payoutGatewayStatus,
                        stripeBalanceState = stripeBalanceState,
                        ingAccountState = ingAccountState,
                        settlementWebhooks = settlementWebhooks,
                        autoPayoutRules = autoPayoutRules,
                        isPayoutSyncing = isPayoutSyncing,
                        onRequestPayout = { amount, ownerId, ownerName, bank, iban, bic, speed, ref, notes ->
                            val needsStepUp = aegisState.requireChallengeForSensitiveActions ||
                                com.example.data.security.TransactionRiskGuard.requiresStepUp(amount)
                            val challengeOk = !needsStepUp ||
                                aegisManager.verifySessionChallenge(currentUserId, "Authorize Payout €${String.format("%.2f", amount)}").verified
                            if (challengeOk) {
                                viewModel.requestOwnerPayout(
                                    amount = amount,
                                    ownerId = ownerId,
                                    ownerName = ownerName,
                                    destinationBank = bank,
                                    destinationIban = iban,
                                    destinationBic = bic,
                                    speed = speed,
                                    reference = ref,
                                    notes = notes
                                )
                                aegisManager.appendAuditBlock(
                                    userId = currentUserId,
                                    action = "PAYOUT_REQUESTED",
                                    summary = "Requested €${String.format("%.2f", amount)} ($speed) to ${SecureFieldCipher.maskIban(iban)}"
                                )
                            } else {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(com.oistars.billings.R.string.risk_stepup_blocked)
                                    )
                                }
                            }
                        },
                        onCancelPayout = { viewModel.cancelPayout(it) },
                        onDeletePayout = { viewModel.deletePayout(it) },
                        onSyncPayouts = {
                            syncStatusMessage = "Saved locally on this device (Google Sign-In removed)."
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Cloud sync requires sign-in. Payout records are saved locally.")
                            }
                        },
                        onRefreshLiveFeed = { viewModel.refreshLivePayoutFeed() },
                        onSaveAutoPayoutRules = { enabled, schedule, minThreshold, reserveFloat ->
                            viewModel.saveAutoPayoutRules(enabled, schedule, minThreshold, reserveFloat)
                        },
                        onExecuteAutoSweepNow = { viewModel.executeAutoSweepNow(businessProfile.billingOwnerName) },
                        syncStatusMessage = syncStatusMessage,
                        ownerName = businessProfile.billingOwnerName,
                        ownerEmail = businessProfile.billingOwnerEmail,
                        businessProfile = businessProfile,
                        livePayoutMode = businessProfile.livePayoutMode,
                        payoutModeReadiness = payoutModeReadiness,
                        onToggleLivePayoutMode = { enabled ->
                            val challengeOk = !enabled || !aegisState.requireChallengeForSensitiveActions ||
                                aegisManager.verifySessionChallenge(currentUserId, "Enable Live Payout Mode").verified
                            if (challengeOk) {
                                viewModel.setLivePayoutMode(enabled)
                                aegisManager.appendAuditBlock(
                                    userId = currentUserId,
                                    action = "PAYOUT_MODE_CHANGED",
                                    summary = if (enabled) "Switched payouts to Live Payout Mode" else "Switched payouts to Ledger Mode"
                                )
                            } else {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Aegis device key challenge failed; mode unchanged.")
                                }
                            }
                        },
                        onOpenNeuralBot = { showNeuralBotStudio = true },
                        onSaveStripePayoutDestination = { email, company, country, ibanVal, bank, curr ->
                            viewModel.saveStripePayoutDestination(email, company, country, ibanVal, bank, curr)
                        },
                        onStartStripeOnboarding = { email, company, country ->
                            viewModel.startStripeOnboarding(
                                ownerEmail = email,
                                companyName = company,
                                country = country,
                                onOpenUrl = { url ->
                                    if (com.example.data.service.StripeHelpers.isValidStripeHostedUrl(url)) {
                                        runCatching {
                                            context.startActivity(
                                                android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(url)
                                                )
                                            )
                                        }
                                    }
                                },
                                onError = { msg ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                }
                            )
                        },
                        onSaveStripeIban = { ibanVal, curr, country, holder, holderType ->
                            viewModel.saveStripeBankIban(
                                iban = ibanVal,
                                currency = curr,
                                country = country,
                                accountHolderName = holder,
                                accountHolderType = holderType,
                                onSuccess = { msg ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                },
                                onError = { msg ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                }
                            )
                        },
                        onOpenExpressDashboard = {
                            viewModel.openStripeExpressDashboard(
                                onOpenUrl = { url ->
                                    if (com.example.data.service.StripeHelpers.isValidStripeHostedUrl(url)) {
                                        runCatching {
                                            context.startActivity(
                                                android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(url)
                                                )
                                            )
                                        }
                                    }
                                },
                                onError = { msg ->
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                }
                            )
                        },
                        onRemoveOldStripeConnection = { nextEmail ->
                            viewModel.removeOldStripeConnection(nextEmail) { msg ->
                                aegisManager.appendAuditBlock(
                                    userId = currentUserId,
                                    action = "STRIPE_CONNECTION_REMOVED",
                                    summary = "Removed old Stripe connection; next owner: $nextEmail"
                                )
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(msg)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                NavigationDestination.SUBSCRIPTIONS -> {
                    SubscriptionsScreen(
                        subscriptions = subscriptions,
                        clients = clients,
                        onSaveSubscription = { id, clientId, clientName, planName, amount, currency, interval, status, notes ->
                            viewModel.saveSubscription(id, clientId, clientName, planName, amount, currency, interval, status, notes)
                        },
                        onDeleteSubscription = { viewModel.deleteSubscription(it) },
                        onGenerateInvoice = { viewModel.generateInvoiceFromSubscription(it) }
                    )
                }

                NavigationDestination.SETTINGS -> {
                    AccountSettingsScreen(
                        userEmail = businessProfile.billingOwnerEmail,
                        userName = businessProfile.billingOwnerName,
                        onUpdateUserName = { userName = it },
                        onUpdateUserEmail = { userEmail = it },
                        businessProfile = businessProfile,
                        onSaveBusinessProfile = { updated ->
                            val bankChanged = updated.normalizedIban != businessProfile.normalizedIban ||
                                updated.normalizedBic != businessProfile.normalizedBic
                            val challengeOk = !bankChanged || !aegisState.requireChallengeForSensitiveActions ||
                                aegisManager.verifySessionChallenge(currentUserId, "Update Payout IBAN/BIC").verified
                            if (challengeOk) {
                                viewModel.saveBusinessProfile(updated)
                                userName = updated.billingOwnerName
                                userEmail = updated.billingOwnerEmail
                                if (bankChanged) {
                                    aegisManager.appendAuditBlock(
                                        userId = currentUserId,
                                        action = "PAYOUT_DESTINATION_UPDATED",
                                        summary = "Updated settlement IBAN to ${SecureFieldCipher.maskIban(updated.normalizedIban)} (${updated.normalizedBic})"
                                    )
                                }
                            } else {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Aegis device key challenge failed; IBAN/BIC unchanged.")
                                }
                            }
                        },
                        onToggleAutoEmailReceipts = { enabled ->
                            viewModel.setAutoEmailReceiptsPreference(enabled)
                        },
                        onToggleBiometricLock = { enabled ->
                            val host = activity
                            if (!enabled && businessProfile.biometricLock && host != null &&
                                BiometricAuthHelper.checkAvailability(host) == BiometricAvailability.AVAILABLE
                            ) {
                                BiometricAuthHelper.authenticate(
                                    activity = host,
                                    title = "Disable Biometric Lock",
                                    subtitle = "Confirm identity to turn off app lock",
                                    onSuccess = {
                                        viewModel.setBiometricLockPreference(false)
                                        isAppLocked = false
                                        aegisManager.appendAuditBlock(currentUserId, "BIOMETRIC_LOCK_CHANGED", "Biometric lock disabled")
                                    },
                                    onError = { msg ->
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("Lock kept enabled: $msg")
                                        }
                                    }
                                )
                            } else {
                                viewModel.setBiometricLockPreference(enabled)
                                if (!enabled) isAppLocked = false
                                aegisManager.appendAuditBlock(currentUserId, "BIOMETRIC_LOCK_CHANGED", "Biometric lock ${if (enabled) "enabled" else "disabled"}")
                            }
                        },
                        isDarkTheme = isDarkTheme,
                        onToggleDarkTheme = { enabled ->
                            onToggleDarkTheme(enabled)
                            viewModel.setDarkThemePreference(enabled)
                        },
                        appLanguage = appLanguage,
                        onSelectLanguage = { lang ->
                            onSelectLanguage(lang)
                            viewModel.setAppLanguagePreference(lang)
                        },
                        onLogout = null,
                        onNavigateToPayouts = { currentDestination = NavigationDestination.PAYOUTS },
                        onNavigateToSecurityCenter = { showSecurityCenter = true },
                        spatialEnabled = spatialEnabled,
                        onToggleSpatialEnabled = { enabled ->
                            onToggleSpatialEnabled(enabled)
                            viewModel.setSpatialEnabledPreference(enabled)
                        },
                        onOpenSpatialStudio = { showSpatialStudio = true },
                        pendingSecurityAlertsCount = activeSecurityAlerts,
                        onSyncToCloud = {
                            syncStatusMessage = "Saved locally on this device (Google Sign-In removed)."
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Cloud sync requires sign-in. All records are saved locally.")
                            }
                        },
                        syncStatusMessage = syncStatusMessage,
                        onUpdateLogoPath = { path -> viewModel.setBusinessLogoPath(path) },
                        onExportEncryptedBackup = { uri, passphrase, onComplete ->
                            viewModel.exportEncryptedBackup(uri, passphrase, onComplete)
                        },
                        onRestoreEncryptedBackup = { uri, passphrase, onComplete ->
                            viewModel.restoreEncryptedBackup(uri, passphrase, onComplete)
                        }
                    )
                }
            }
        }
        }
    }
    }

    // Modal sheet for creating invoice directly for a client
    if (showCreateInvoiceSheet) {
        CreateInvoiceSheet(
            clients = clients,
            preselectedClient = clientForNewInvoice,
            onDismiss = {
                showCreateInvoiceSheet = false
                clientForNewInvoice = null
            },
            onSaveInvoice = { clientId, clientName, clientEmail, items, paymentTerms, notes, status, currency ->
                viewModel.saveInvoice(
                    id = null,
                    clientId = clientId,
                    clientName = clientName,
                    clientEmail = clientEmail,
                    items = items,
                    paymentTerms = paymentTerms,
                    notes = notes,
                    status = status,
                    currency = currency
                )
                showCreateInvoiceSheet = false
                clientForNewInvoice = null
            }
        )
    }

    // Modal detailed view triggered when a client is selected from Firestore or dashboard
    selectedClientForDetail?.let { client ->
        ClientDetailModal(
            client = client,
            invoices = invoices,
            subscriptions = subscriptions,
            onDismiss = { selectedClientForDetail = null },
            onCreateInvoiceForClient = { cl ->
                selectedClientForDetail = null
                clientForNewInvoice = cl
                showCreateInvoiceSheet = true
            },
            onMarkInvoiceAsPaid = { inv ->
                viewModel.markInvoiceAsPaid(inv)
            },
            onBillSubscriptionNow = { sub ->
                viewModel.generateInvoiceFromSubscription(sub)
            }
        )
    }
}

@Composable
fun BiometricLockOverlay(
    ownerName: String,
    aegisDid: String? = null,
    errorMessage: String?,
    onUnlock: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("biometric_lock_overlay"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(OceanBlue.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "App Locked",
                            tint = OceanBlue,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.lock_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.lock_subtitle, ownerName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (!aegisDid.isNullOrBlank()) {
                        Surface(
                            color = OceanBlue.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Aegis DID Guard: ${aegisDid.take(24)}…",
                                color = OceanBlue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            color = StatusOverdue.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage,
                                color = StatusOverdue,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Button(
                        onClick = onUnlock,
                        colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_biometric_unlock")
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.lock_button), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(text = "Hello $name!", modifier = modifier)
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    MyApplicationTheme { Greeting("Android") }
}
