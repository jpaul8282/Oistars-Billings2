package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.rememberCoroutineScope
import com.example.data.firebase.FirebaseAuthManager
import com.example.data.firebase.FirestoreSyncManager
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import com.example.data.local.ClientEntity
import com.example.ui.screens.AccountSettingsScreen
import com.example.ui.screens.ClientDashboardScreen
import com.example.ui.screens.ClientsScreen
import com.example.ui.screens.FirestoreClientsScreen
import com.example.ui.screens.ClientDetailModal
import com.example.ui.screens.CreateInvoiceSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InvoicesScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.OwnerPayoutScreen
import com.example.ui.screens.SecurityOperationsScreen
import com.example.ui.screens.StoreCatalogScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.theme.AccentGold
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.NavyDark
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.viewmodel.ActiveStripePaymentSession
import com.example.ui.viewmodel.BillingViewModel
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storefront
import com.stripe.android.PaymentConfiguration
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult

enum class NavigationDestination(val title: String, val icon: ImageVector, val tag: String) {
    DASHBOARD("Home", Icons.Default.Dashboard, "nav_dashboard"),
    INVOICES("Invoices", Icons.Default.Receipt, "nav_invoices"),
    STORE("Store", Icons.Default.Storefront, "nav_store"),
    CLIENTS("Clients", Icons.Default.Business, "nav_clients"),
    PAYOUTS("Payouts", Icons.Default.Payments, "nav_payouts"),
    SUBSCRIPTIONS("Retainers", Icons.Default.Autorenew, "nav_subscriptions"),
    SETTINGS("Settings", Icons.Default.Settings, "nav_settings")
}

class MainActivity : ComponentActivity() {
    private var paymentSheet: PaymentSheet? = null
    private var activeResultHandler: ((PaymentSheetResult) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        paymentSheet = PaymentSheet.Builder { result ->
            activeResultHandler?.invoke(result)
        }.build(this)

        enableEdgeToEdge()
        setContent {
            var isDarkTheme by remember { mutableStateOf(false) }

            MyApplicationTheme(darkTheme = isDarkTheme) {
                AuthGatedBillingRoot(
                    isDarkTheme = isDarkTheme,
                    onToggleDarkTheme = { isDarkTheme = it },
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

@Composable
fun AuthGatedBillingRoot(
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onPresentStripePaymentSheet: ((ActiveStripePaymentSession, (PaymentSheetResult) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val firebaseAuth = remember { FirebaseAuth.getInstance() }
    val authManager = remember(context) { FirebaseAuthManager(context, firebaseAuth) }
    var currentFirebaseUser by remember { mutableStateOf(firebaseAuth.currentUser) }

    DisposableEffect(firebaseAuth) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentFirebaseUser = auth.currentUser
        }
        firebaseAuth.addAuthStateListener(listener)
        onDispose { firebaseAuth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (firebaseAuth.currentUser == null) {
            authManager.attemptAutoSignIn(context)
        }
    }

    val signedInUser = currentFirebaseUser
    if (signedInUser == null) {
        LoginScreen(
            onLoginSuccess = { _, _ ->
                currentFirebaseUser = firebaseAuth.currentUser
            },
            modifier = Modifier.fillMaxSize()
        )
    } else {
        val uid = signedInUser.uid
        key(uid) {
            val userViewModel: BillingViewModel = viewModel(key = uid)
            MainBillingApp(
                currentUserId = uid,
                initialUserEmail = signedInUser.email ?: "westerveldjp@gmail.com",
                initialUserName = signedInUser.displayName ?: "Jurgen Paul Westerveld",
                isDarkTheme = isDarkTheme,
                onToggleDarkTheme = onToggleDarkTheme,
                onSignOut = {
                    coroutineScope.launch {
                        authManager.signOut()
                    }
                },
                viewModel = userViewModel,
                onPresentStripePaymentSheet = onPresentStripePaymentSheet
            )
        }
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
    onSignOut: () -> Unit = {},
    viewModel: BillingViewModel = viewModel(),
    onPresentStripePaymentSheet: ((ActiveStripePaymentSession, (PaymentSheetResult) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val firestoreSyncManager = remember { FirestoreSyncManager(context) }
    var syncStatusMessage by remember { mutableStateOf<String?>(null) }

    var userEmail by remember(currentUserId) { mutableStateOf(initialUserEmail) }
    var userName by remember(currentUserId) { mutableStateOf(initialUserName) }

    var currentDestination by remember { mutableStateOf(NavigationDestination.DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Observe ViewModel Streams
    val metrics by viewModel.financialMetrics.collectAsStateWithLifecycle()
    val invoices by viewModel.allInvoices.collectAsStateWithLifecycle()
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

    var showSecurityCenter by remember { mutableStateOf(false) }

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

    if (currentDestination != NavigationDestination.DASHBOARD && !showSecurityCenter) {
        BackHandler {
            currentDestination = NavigationDestination.DASHBOARD
        }
    }

    // Create Invoice Sheet State triggered from Clients or Dashboard
    var clientForNewInvoice by remember { mutableStateOf<ClientEntity?>(null) }
    var showCreateInvoiceSheet by remember { mutableStateOf(false) }
    var selectedClientForDetail by remember { mutableStateOf<ClientEntity?>(null) }
    var clientSubTab by remember { mutableStateOf(0) } // 0: Firestore Clients, 1: Cloud Metrics, 2: Local Ledger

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
            onApproveContainment = { viewModel.approveThreatContainment(it, operatorName = userName) },
            onDismissThreat = { viewModel.dismissSecurityThreat(it, operatorName = userName) },
            onUpdatePolicy = { viewModel.updateContainmentPolicy(it, operatorName = userName) },
            onBack = { showSecurityCenter = false },
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    val overdueCount = metrics.overdueInvoicesCount
    val activeSecurityAlerts = securityPostureMetrics.activeThreatsCount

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

                    // User Profile / Settings Avatar Shortcut
                    Box(
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable { currentDestination = NavigationDestination.SETTINGS },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = userName.take(2).uppercase(),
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
                                    text = destination.title,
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
    ) { innerPadding ->
        Crossfade(
            targetState = currentDestination,
            modifier = Modifier.padding(innerPadding),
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
                        onPayInvoiceWithStripe = { viewModel.startInvoiceStripePayment(it) }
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
                        stripePublishableState = stripePublishableState,
                        onPayWithStripe = { viewModel.startInvoiceStripePayment(it) }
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
                    Column(modifier = Modifier.fillMaxSize()) {
                        TabRow(
                            selectedTabIndex = clientSubTab,
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = OceanBlue
                        ) {
                            Tab(
                                selected = clientSubTab == 0,
                                onClick = { clientSubTab = 0 },
                                text = { Text("Firestore Clients", fontWeight = FontWeight.SemiBold) },
                                icon = { Icon(Icons.Default.Cloud, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.testTag("tab_firestore_clients_list")
                            )
                            Tab(
                                selected = clientSubTab == 1,
                                onClick = { clientSubTab = 1 },
                                text = { Text("Cloud Metrics", fontWeight = FontWeight.SemiBold) },
                                icon = { Icon(Icons.Default.Business, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.testTag("tab_firestore_client_dashboard")
                            )
                            Tab(
                                selected = clientSubTab == 2,
                                onClick = { clientSubTab = 2 },
                                text = { Text("Local Ledger", fontWeight = FontWeight.SemiBold) },
                                icon = { Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.testTag("tab_local_client_ledger")
                            )
                        }

                        when (clientSubTab) {
                            0 -> {
                                FirestoreClientsScreen(
                                    userId = currentUserId,
                                    firestoreSyncManager = firestoreSyncManager,
                                    fallbackClients = clients,
                                    fallbackInvoices = invoices,
                                    onClientSelected = { firestoreClient ->
                                        selectedClientForDetail = firestoreClient.toLocalEntity()
                                    },
                                    onCreateInvoiceForClient = { clientId, clientName ->
                                        val entity = clients.find { it.id == clientId } ?: ClientEntity(
                                            id = clientId,
                                            name = clientName
                                        )
                                        clientForNewInvoice = entity
                                        showCreateInvoiceSheet = true
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            1 -> {
                                ClientDashboardScreen(
                                    userId = currentUserId,
                                    billingOwnerName = userName,
                                    firestoreSyncManager = firestoreSyncManager,
                                    localClients = clients,
                                    localInvoices = invoices,
                                    onCreateInvoiceForClient = { clientId, clientName ->
                                        val entity = clients.find { it.id == clientId } ?: ClientEntity(
                                            id = clientId,
                                            name = clientName
                                        )
                                        clientForNewInvoice = entity
                                        showCreateInvoiceSheet = true
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            else -> {
                                ClientsScreen(
                                    clients = clients,
                                    invoices = invoices,
                                    onSaveClient = { id, name, contact, email, phone, tax, address, country, currency, terms, notes ->
                                        viewModel.saveClient(id, name, contact, email, phone, tax, address, country, currency, terms, notes)
                                    },
                                    onDeleteClient = { viewModel.deleteClient(it) },
                                    onCreateInvoiceForClient = { client ->
                                        clientForNewInvoice = client
                                        showCreateInvoiceSheet = true
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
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
                        },
                        onCancelPayout = { viewModel.cancelPayout(it) },
                        onDeletePayout = { viewModel.deletePayout(it) },
                        onSyncPayouts = {
                            coroutineScope.launch {
                                syncStatusMessage = "Syncing owner payouts with Firestore..."
                                val res = firestoreSyncManager.syncPayoutsToCloud(currentUserId, payouts)
                                res.onSuccess {
                                    syncStatusMessage = "Synced $it payout records to Firestore!"
                                    snackbarHostState.showSnackbar("Synced owner payouts to Cloud Firestore!")
                                }.onFailure { e ->
                                    syncStatusMessage = "Payout sync error: ${e.localizedMessage ?: "Network error"}"
                                    snackbarHostState.showSnackbar("Payout sync failed: ${e.localizedMessage ?: "Error"}")
                                }
                            }
                        },
                        onRefreshLiveFeed = { viewModel.refreshLivePayoutFeed() },
                        onSaveAutoPayoutRules = { enabled, schedule, minThreshold, reserveFloat ->
                            viewModel.saveAutoPayoutRules(enabled, schedule, minThreshold, reserveFloat)
                        },
                        onExecuteAutoSweepNow = { viewModel.executeAutoSweepNow(userName) },
                        syncStatusMessage = syncStatusMessage,
                        ownerName = userName,
                        ownerEmail = userEmail,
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
                        userEmail = userEmail,
                        userName = userName,
                        onUpdateUserName = { userName = it },
                        onUpdateUserEmail = { userEmail = it },
                        isDarkTheme = isDarkTheme,
                        onToggleDarkTheme = onToggleDarkTheme,
                        onLogout = {
                            onSignOut()
                        },
                        onNavigateToPayouts = { currentDestination = NavigationDestination.PAYOUTS },
                        onNavigateToSecurityCenter = { showSecurityCenter = true },
                        pendingSecurityAlertsCount = activeSecurityAlerts,
                        onSyncToCloud = {
                            coroutineScope.launch {
                                syncStatusMessage = "Syncing local records with Firestore..."
                                val payments = viewModel.allPayments.value
                                val result = firestoreSyncManager.syncAllToCloud(currentUserId, clients, invoices, subscriptions, payments, payouts)
                                result.onSuccess {
                                    syncStatusMessage = "Synced ${clients.size} stores, ${invoices.size} invoices, ${subscriptions.size} retainers & ${payouts.size} payouts to Firestore!"
                                    snackbarHostState.showSnackbar("Synced to Firestore successfully!")
                                }.onFailure { e ->
                                    syncStatusMessage = "Sync error: ${e.localizedMessage ?: "Network error"}"
                                    snackbarHostState.showSnackbar("Sync failed: ${e.localizedMessage ?: "Error"}")
                                }
                            }
                        },
                        syncStatusMessage = syncStatusMessage
                    )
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
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(text = "Hello $name!", modifier = modifier)
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    MyApplicationTheme { Greeting("Android") }
}
