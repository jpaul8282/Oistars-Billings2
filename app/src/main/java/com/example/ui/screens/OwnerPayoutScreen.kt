package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import java.util.Locale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.InvoiceEntity
import com.example.data.local.PayoutEntity
import com.example.data.local.PayoutSpeed
import com.example.data.local.PayoutStatus
import com.example.data.model.BusinessProfile
import com.example.data.model.Order
import com.example.data.service.AutoPayoutRules
import com.example.data.service.IngLiveAccountState
import com.example.data.service.PayoutGatewayStatus
import com.example.data.service.PayoutModeReadiness
import com.example.data.service.SettlementWebhookEvent
import com.example.data.service.StripeLiveBalanceState
import com.example.ui.components.Formatters
import com.example.ui.components.LivePayoutModeCard
import com.example.ui.theme.AccentGold
import com.example.ui.theme.NavyDark
import com.example.ui.theme.NavyLight
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusDraft
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPending
import com.example.ui.viewmodel.OwnerPayoutMetrics
import com.oistars.billings.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerPayoutScreen(
    metrics: OwnerPayoutMetrics,
    payouts: List<PayoutEntity>,
    orders: List<Order> = emptyList(),
    invoices: List<InvoiceEntity> = emptyList(),
    gatewayStatus: PayoutGatewayStatus = PayoutGatewayStatus(),
    stripeBalanceState: StripeLiveBalanceState = StripeLiveBalanceState(),
    ingAccountState: IngLiveAccountState = IngLiveAccountState(),
    settlementWebhooks: List<SettlementWebhookEvent> = emptyList(),
    autoPayoutRules: AutoPayoutRules = AutoPayoutRules(),
    isPayoutSyncing: Boolean = false,
    onRequestPayout: (
        amount: Double,
        ownerId: String,
        ownerName: String,
        destinationBank: String,
        destinationIban: String,
        destinationBic: String,
        speed: PayoutSpeed,
        reference: String,
        notes: String
    ) -> Unit,
    onCancelPayout: (PayoutEntity) -> Unit,
    onDeletePayout: (PayoutEntity) -> Unit,
    onSyncPayouts: (() -> Unit)? = null,
    onRefreshLiveFeed: () -> Unit = {},
    onSaveAutoPayoutRules: (enabled: Boolean, schedule: String, minThreshold: Double, reserveFloat: Double) -> Unit = { _, _, _, _ -> },
    onExecuteAutoSweepNow: () -> Unit = {},
    syncStatusMessage: String? = null,
    ownerName: String = "Jurgen Paul Westerveld",
    ownerEmail: String = "westerveldjp@gmail.com",
    businessProfile: BusinessProfile = BusinessProfile(
        billingOwnerName = ownerName,
        billingOwnerEmail = ownerEmail
    ),
    livePayoutMode: Boolean = businessProfile.livePayoutMode,
    payoutModeReadiness: PayoutModeReadiness = PayoutModeReadiness.evaluate(
        profile = businessProfile,
        stripeState = stripeBalanceState,
        ingState = ingAccountState
    ),
    onToggleLivePayoutMode: (Boolean) -> Unit = {},
    onOpenNeuralBot: (() -> Unit)? = null,
    onSaveStripePayoutDestination: (
        ownerEmail: String,
        companyName: String,
        country: String,
        iban: String,
        bankName: String,
        currency: String
    ) -> Unit = { _, _, _, _, _, _ -> },
    onStartStripeOnboarding: (
        ownerEmail: String,
        companyName: String,
        country: String
    ) -> Unit = { _, _, _ -> },
    onSaveStripeIban: (
        iban: String,
        currency: String,
        country: String,
        accountHolderName: String,
        accountHolderType: String
    ) -> Unit = { _, _, _, _, _ -> },
    onOpenExpressDashboard: () -> Unit = {},
    onRemoveOldStripeConnection: (nextOwnerEmail: String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeOwnerName = businessProfile.billingOwnerName.ifBlank { ownerName }
    val activeOwnerEmail = businessProfile.billingOwnerEmail.ifBlank { ownerEmail }
    val activeLegalName = businessProfile.legalName
    val activeBankName = businessProfile.bankName
    val activeFormattedIban = businessProfile.formattedIban
    val activeNormalizedIban = businessProfile.normalizedIban
    val activeBic = businessProfile.normalizedBic
    var showRequestDialog by remember { mutableStateOf(false) }
    var showPayoutDestinationDialog by remember { mutableStateOf(false) }
    var selectedPayoutForDetail by remember { mutableStateOf<PayoutEntity?>(null) }
    var selectedStatusFilter by remember { mutableStateOf("ALL") }

    // Auto payout configuration states synced with Cloud Firestore rules
    var autoPayoutEnabled by remember(autoPayoutRules) { mutableStateOf(autoPayoutRules.enabled) }
    var autoPayoutSchedule by remember(autoPayoutRules) { mutableStateOf(autoPayoutRules.schedule) }
    var minThreshold by remember(autoPayoutRules) { mutableStateOf("%.2f".format(Locale.US, autoPayoutRules.minThreshold)) }
    var reserveAmount by remember(autoPayoutRules) { mutableStateOf("%.2f".format(Locale.US, autoPayoutRules.reserveFloat)) }
    var scheduleExpanded by remember { mutableStateOf(false) }
    val schedules = listOf(
        "Instant on Clearance",
        "Weekly (Every Friday at 17:00 CET)",
        "Bi-weekly (15th and End of Month)",
        "Monthly (1st of month)"
    )

    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    val filteredPayouts = remember(payouts, selectedStatusFilter) {
        when (selectedStatusFilter) {
            "COMPLETED" -> payouts.filter { it.status.equals(PayoutStatus.COMPLETED.name, ignoreCase = true) }
            "PROCESSING" -> payouts.filter {
                it.status.equals(PayoutStatus.PROCESSING.name, ignoreCase = true) ||
                it.status.equals(PayoutStatus.SCHEDULED.name, ignoreCase = true)
            }
            "CANCELLED" -> payouts.filter { it.status.equals(PayoutStatus.CANCELLED.name, ignoreCase = true) }
            else -> payouts
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("owner_payout_screen")
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Live Payout Mode Toggle & Readiness Checklist
        item {
            LivePayoutModeCard(
                livePayoutMode = livePayoutMode,
                readiness = payoutModeReadiness,
                isSyncing = isPayoutSyncing,
                onToggleLivePayoutMode = onToggleLivePayoutMode,
                onCheckReadiness = onRefreshLiveFeed
            )
        }

        if (onOpenNeuralBot != null) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenNeuralBot() }
                        .testTag("payouts_open_neural_bot_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(OceanBlue.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Psychology,
                                    contentDescription = stringResource(R.string.neural_launcher_title),
                                    tint = OceanBlue,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.neural_launcher_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.neural_launcher_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.neural_open_action),
                            tint = OceanBlue
                        )
                    }
                }
            }
        }

        // Live Gateway Health Strip
        item {
            LivePayoutGatewayStrip(
                gatewayStatus = gatewayStatus,
                isSyncing = isPayoutSyncing,
                onRefreshFeed = onRefreshLiveFeed
            )
        }

        // Live Stripe Payouts & Treasury Connect Card
        item {
            LiveStripeConnectCard(
                stripeState = stripeBalanceState,
                isSyncing = isPayoutSyncing,
                onRefreshStripe = onRefreshLiveFeed,
                onOpenPayoutDestination = { showPayoutDestinationDialog = true },
                onRemoveOldConnection = {
                    onRemoveOldStripeConnection(
                        businessProfile.stripeOwnerEmail.ifBlank { BusinessProfile.DEFAULT_STRIPE_OWNER_EMAIL }
                    )
                }
            )
        }

        // Live ING Bank Open Banking Card
        item {
            LiveIngBankConnectCard(
                ingState = ingAccountState,
                isSyncing = isPayoutSyncing,
                onRefreshIng = onRefreshLiveFeed
            )
        }

        // Section 1: Owner Profile & Verified Settlement Account Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("owner_profile_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(NavyDark),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = activeOwnerName.take(2).uppercase().ifBlank { "JW" },
                                color = AccentGold,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = activeOwnerName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.Verified,
                                    contentDescription = stringResource(R.string.payout_verified_owner_cd),
                                    tint = OceanBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = stringResource(R.string.payout_beneficiary_owner, activeLegalName),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = activeOwnerEmail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(12.dp))

                    // Bank Account details row
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.AccountBalance,
                                contentDescription = null,
                                tint = StatusPaid,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "$activeBankName • Wero & SEPA",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        color = OceanBlue.copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.payout_wero_instant_badge),
                                            color = OceanBlue,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Surface(
                                        color = StatusPaid.copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.payout_active_badge),
                                            color = StatusPaid,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "$activeFormattedIban • BIC: $activeBic",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = stringResource(R.string.payout_epi_identifier, activeOwnerEmail),
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                            }

                            IconButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(activeNormalizedIban))
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.payout_iban_copied_toast, activeNormalizedIban),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = stringResource(R.string.payout_copy_iban_cd),
                                    tint = OceanBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Primary Available Balance & Hero Payout Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("available_balance_card"),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = NavyDark),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = AccentGold.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Payments,
                                    contentDescription = null,
                                    tint = AccentGold,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(18.dp)
                                    )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.payout_available_eyebrow),
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                        }

                        Surface(
                            color = Color.White.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = AccentGold,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = stringResource(R.string.payout_sepa_free_badge),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = Formatters.formatCurrency(metrics.availableBalance, metrics.currency),
                        color = Color.White,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = stringResource(R.string.payout_hero_subtitle),
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showRequestDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("btn_request_payout")
                        ) {
                            Icon(
                                Icons.Default.ArrowOutward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.payout_request_button),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        if (onSyncPayouts != null) {
                            OutlinedButton(
                                onClick = onSyncPayouts,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = androidx.compose.foundation.BorderStroke(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier
                                    .height(46.dp)
                                    .testTag("btn_sync_payouts")
                            ) {
                                Icon(
                                    Icons.Default.Sync,
                                    contentDescription = stringResource(R.string.payout_sync_cloud_cd),
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.payout_sync_cloud), fontSize = 13.sp)
                            }
                        }
                    }

                    if (!syncStatusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = syncStatusMessage,
                            color = AccentGold,
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                    Spacer(modifier = Modifier.height(14.dp))

                    // Secondary Sub-metrics: In Transit & Lifetime Withdrawn
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.payout_in_transit_label),
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = Formatters.formatCurrency(metrics.pendingPayoutsAmount, metrics.currency),
                                color = if (metrics.pendingPayoutsAmount > 0) AccentGold else Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.payout_lifetime_draws_label),
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = Formatters.formatCurrency(metrics.totalPaidOutLifetime, metrics.currency),
                                color = StatusPaid,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }

        // Section 2B: Revenue Settlement & Funds Breakdown (Pending vs. Cleared Funds based on Order status)
        item {
            RevenueFundsBreakdownCard(
                metrics = metrics,
                orders = orders,
                modifier = Modifier.testTag("revenue_breakdown_section")
            )
        }

        // Section 2C: Order Settlement Ledger by Order Status
        item {
            OrderSettlementLedgerCard(
                orders = orders,
                modifier = Modifier.testTag("order_settlement_ledger_card")
            )
        }

        // Section 3: Automated Payout Rules & Working Capital Settings
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auto_payout_settings_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Tune,
                                contentDescription = null,
                                tint = OceanBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.payout_auto_rules_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Switch(
                            checked = autoPayoutEnabled,
                            onCheckedChange = { autoPayoutEnabled = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = OceanBlue
                            )
                        )
                    }

                    Text(
                        text = if (autoPayoutEnabled)
                            stringResource(R.string.payout_auto_rules_active)
                        else
                            stringResource(R.string.payout_auto_rules_paused),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (autoPayoutEnabled) {
                        ExposedDropdownMenuBox(
                            expanded = scheduleExpanded,
                            onExpandedChange = { scheduleExpanded = !scheduleExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = autoPayoutSchedule,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text(stringResource(R.string.payout_schedule_label)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = scheduleExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            )
                            ExposedDropdownMenu(
                                expanded = scheduleExpanded,
                                onDismissRequest = { scheduleExpanded = false }
                            ) {
                                schedules.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s) },
                                        onClick = {
                                            autoPayoutSchedule = s
                                            scheduleExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = minThreshold,
                                onValueChange = { minThreshold = it },
                                label = { Text(stringResource(R.string.payout_min_threshold_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )

                            OutlinedTextField(
                                value = reserveAmount,
                                onValueChange = { reserveAmount = it },
                                label = { Text(stringResource(R.string.payout_reserve_float_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveAutoPayoutRules(
                                    autoPayoutEnabled,
                                    autoPayoutSchedule,
                                    minThreshold.toDoubleOrNull() ?: 500.0,
                                    reserveAmount.toDoubleOrNull() ?: 250.0
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("btn_save_auto_payout_rules")
                        ) {
                            Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.payout_save_rules), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        OutlinedButton(
                            onClick = onExecuteAutoSweepNow,
                            enabled = autoPayoutEnabled && !isPayoutSyncing,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("btn_execute_auto_sweep")
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null, tint = AccentGold, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.payout_auto_sweep), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Section 3B: Live Wero / SEPA Settlement Webhook Stream
        item {
            LiveSettlementWebhookFeedCard(
                webhooks = settlementWebhooks
            )
        }

        // Section 4: Payout History Header & Filter Chips
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.payout_history_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Surface(
                        color = OceanBlue.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.payout_records_count, filteredPayouts.size),
                            color = OceanBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedStatusFilter == "ALL",
                        onClick = { selectedStatusFilter = "ALL" },
                        label = { Text(stringResource(R.string.payout_filter_all, payouts.size)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OceanBlue.copy(alpha = 0.15f),
                            selectedLabelColor = OceanBlue
                        )
                    )
                    FilterChip(
                        selected = selectedStatusFilter == "COMPLETED",
                        onClick = { selectedStatusFilter = "COMPLETED" },
                        label = { Text(stringResource(R.string.payout_filter_completed, metrics.completedPayoutsCount)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StatusPaid.copy(alpha = 0.15f),
                            selectedLabelColor = StatusPaid
                        )
                    )
                    FilterChip(
                        selected = selectedStatusFilter == "PROCESSING",
                        onClick = { selectedStatusFilter = "PROCESSING" },
                        label = { Text(stringResource(R.string.payout_filter_in_transit, metrics.inTransitPayoutsCount)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StatusPending.copy(alpha = 0.15f),
                            selectedLabelColor = StatusPending
                        )
                    )
                }
            }
        }

        // Section 5: Payout Records List
        if (filteredPayouts.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Default.HourglassTop,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.payout_empty_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.payout_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredPayouts, key = { it.id }) { payout ->
                PayoutListItemCard(
                    payout = payout,
                    onClick = { selectedPayoutForDetail = payout }
                )
            }
        }
    }

    // Modal 1: Request Owner Payout Dialog
    if (showRequestDialog) {
        RequestPayoutDialog(
            availableBalance = metrics.availableBalance,
            currency = metrics.currency,
            beneficiaryName = activeOwnerName,
            beneficiaryBank = activeBankName,
            beneficiaryIban = activeFormattedIban,
            beneficiaryBic = activeBic,
            stripeConfigured = stripeBalanceState.isConfigured,
            stripeAvailableBalanceEur = stripeBalanceState.availableBalanceEur,
            ingConfigured = ingAccountState.isConfigured,
            ingAvailableBalanceEur = ingAccountState.availableBalanceEur,
            onDismiss = { showRequestDialog = false },
            onConfirm = { amount, speed, reference, notes ->
                onRequestPayout(
                    amount,
                    "jurgen-westerveld",
                    activeOwnerName,
                    activeBankName,
                    activeFormattedIban,
                    activeBic,
                    speed,
                    reference,
                    notes
                )
                showRequestDialog = false
            }
        )
    }

    // Modal 2: Payout Detail / Receipt Dialog
    selectedPayoutForDetail?.let { payout ->
        PayoutDetailDialog(
            payout = payout,
            onDismiss = { selectedPayoutForDetail = null },
            onCancelPayout = {
                onCancelPayout(payout)
                selectedPayoutForDetail = null
                Toast.makeText(
                    context,
                    context.getString(R.string.payout_cancelled_toast, payout.id),
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDeletePayout = {
                onDeletePayout(payout)
                selectedPayoutForDetail = null
            }
        )
    }

    if (showPayoutDestinationDialog) {
        com.example.ui.components.PayoutDestinationDialog(
            businessProfile = businessProfile,
            stripeState = stripeBalanceState,
            onDismiss = { showPayoutDestinationDialog = false },
            onSaveDestination = { email, company, country, ibanVal, bank, curr ->
                onSaveStripePayoutDestination(email, company, country, ibanVal, bank, curr)
                showPayoutDestinationDialog = false
            },
            onStartStripeOnboarding = { email, company, country ->
                onStartStripeOnboarding(email, company, country)
            },
            onSaveStripeIban = { ibanVal, curr, country, holder, holderType ->
                onSaveStripeIban(ibanVal, curr, country, holder, holderType)
            },
            onOpenExpressDashboard = onOpenExpressDashboard,
            onRemoveOldConnection = { nextEmail ->
                onRemoveOldStripeConnection(nextEmail)
                showPayoutDestinationDialog = false
            }
        )
    }
}

@Composable
fun PayoutListItemCard(
    payout: PayoutEntity,
    onClick: () -> Unit
) {
    val isCompleted = payout.status.equals(PayoutStatus.COMPLETED.name, ignoreCase = true)
    val isProcessing = payout.status.equals(PayoutStatus.PROCESSING.name, ignoreCase = true) ||
                       payout.status.equals(PayoutStatus.SCHEDULED.name, ignoreCase = true)

    val statusColor = when {
        isCompleted -> StatusPaid
        isProcessing -> StatusPending
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val statusBg = when {
        isCompleted -> StatusPaid.copy(alpha = 0.12f)
        isProcessing -> StatusPending.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payout_item_${payout.id}")
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = statusBg,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val isFast = payout.payoutSpeed == PayoutSpeed.WERO_INSTANT.name ||
                        payout.payoutSpeed == PayoutSpeed.INSTANT.name ||
                        payout.payoutSpeed == PayoutSpeed.STRIPE_INSTANT.name ||
                        payout.payoutSpeed == PayoutSpeed.ING_SEPA_INSTANT.name
                    Icon(
                        imageVector = if (payout.isStripePayout) Icons.Default.CreditCard else if (isFast) Icons.Default.Bolt else Icons.Default.AccountBalance,
                        contentDescription = null,
                        tint = when {
                            payout.isStripePayout -> OceanBlue
                            payout.isIngPayout || payout.payoutSpeed == PayoutSpeed.WERO_INSTANT.name -> AccentGold
                            else -> statusColor
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = payout.reference.ifBlank { stringResource(R.string.payout_default_ref) },
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (payout.isStripePayout) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = NavyDark.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "STRIPE",
                                color = OceanBlue,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    } else if (payout.isIngPayout) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = AccentGold.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "ING BANK",
                                color = AccentGold,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    } else if (payout.payoutSpeed == PayoutSpeed.WERO_INSTANT.name) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = OceanBlue.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = "WERO",
                                color = OceanBlue,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = when {
                        !payout.stripePayoutId.isNullOrBlank() ->
                            "${payout.stripePayoutId} • ${payout.destinationBank} •••• ${payout.destinationIban.takeLast(4)}"
                        !payout.ingTransactionId.isNullOrBlank() ->
                            "${payout.ingTransactionId} • ${payout.destinationBank} •••• ${payout.destinationIban.takeLast(4)}"
                        else ->
                            "${payout.destinationBank} • •••• ${payout.destinationIban.takeLast(4)}"
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = Formatters.formatDate(payout.initiatedAt),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatCurrency(payout.amount, payout.currency),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(4.dp))

                Surface(
                    color = statusBg,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = payout.payoutStatus.label,
                        color = statusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestPayoutDialog(
    availableBalance: Double,
    currency: String,
    beneficiaryName: String,
    beneficiaryBank: String,
    beneficiaryIban: String,
    beneficiaryBic: String,
    stripeConfigured: Boolean = false,
    stripeAvailableBalanceEur: Double = 0.0,
    ingConfigured: Boolean = false,
    ingAvailableBalanceEur: Double = 0.0,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, speed: PayoutSpeed, reference: String, notes: String) -> Unit
) {
    var amountInput by remember { mutableStateOf(if (availableBalance > 0) "%.2f".format(Locale.US, availableBalance) else "500.00") }
    var selectedSpeed by remember {
        mutableStateOf(
            when {
                stripeConfigured -> PayoutSpeed.STRIPE_INSTANT
                ingConfigured -> PayoutSpeed.ING_SEPA_INSTANT
                else -> PayoutSpeed.WERO_INSTANT
            }
        )
    }
    var referenceText by remember { mutableStateOf("Owner Draw - Oistars International") }
    var notesText by remember { mutableStateOf("") }

    val enteredAmount = amountInput.toDoubleOrNull() ?: 0.0
    val isStripeSpeed = selectedSpeed == PayoutSpeed.STRIPE_INSTANT || selectedSpeed == PayoutSpeed.STRIPE_STANDARD
    val isIngSpeed = selectedSpeed == PayoutSpeed.ING_SEPA_INSTANT
    val maxWithdrawable = when {
        isStripeSpeed && stripeConfigured && stripeAvailableBalanceEur > 0.0 -> stripeAvailableBalanceEur
        isIngSpeed && ingConfigured && ingAvailableBalanceEur > 0.0 -> ingAvailableBalanceEur
        else -> availableBalance
    }
    val isAmountValid = enteredAmount > 0 &&
        enteredAmount <= (maxWithdrawable + 0.01) &&
        (!isStripeSpeed || stripeConfigured) &&
        (!isIngSpeed || ingConfigured)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = OceanBlue.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(
                        Icons.Default.Payments,
                        contentDescription = null,
                        tint = OceanBlue,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(stringResource(R.string.payout_dialog_title), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(stringResource(R.string.payout_dialog_subtitle), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("request_payout_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Balance Banner
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                isStripeSpeed && stripeConfigured -> stringResource(R.string.payout_bal_stripe)
                                isIngSpeed && ingConfigured -> stringResource(R.string.payout_bal_ing)
                                else -> stringResource(R.string.payout_bal_available)
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            Formatters.formatCurrency(maxWithdrawable, currency),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = OceanBlue
                        )
                    }
                }

                // Quick percentage chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.25 to "25%", 0.50 to "50%", 0.75 to "75%", 1.0 to "100%").forEach { (fraction, label) ->
                        OutlinedButton(
                            onClick = {
                                val calc = (maxWithdrawable * fraction)
                                amountInput = "%.2f".format(Locale.US, calc)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                        ) {
                            Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Amount input field
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text(stringResource(R.string.payout_amount_label)) },
                    prefix = { Text("€ ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = !isAmountValid && amountInput.isNotBlank(),
                    supportingText = {
                        if (isStripeSpeed && !stripeConfigured) {
                            Text(stringResource(R.string.payout_err_stripe_key), color = StatusPending)
                        } else if (isIngSpeed && !ingConfigured) {
                            Text(stringResource(R.string.payout_err_ing_key), color = StatusPending)
                        } else if (enteredAmount > maxWithdrawable) {
                            Text(stringResource(R.string.payout_err_exceeds), color = StatusOverdue)
                        } else if (enteredAmount <= 0 && amountInput.isNotBlank()) {
                            Text(stringResource(R.string.payout_err_zero), color = StatusOverdue)
                        } else {
                            Text(stringResource(R.string.payout_fee_free))
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payout_amount_input")
                )

                // Speed Selector Cards
                Text(stringResource(R.string.payout_method_title), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Stripe Instant Option
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("option_stripe_instant")
                            .clickable { selectedSpeed = PayoutSpeed.STRIPE_INSTANT },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedSpeed == PayoutSpeed.STRIPE_INSTANT) OceanBlue.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        border = if (selectedSpeed == PayoutSpeed.STRIPE_INSTANT) androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = OceanBlue
                        ) else null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.CreditCard, contentDescription = null, tint = OceanBlue, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.payout_speed_stripe_instant), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            color = if (stripeConfigured) StatusPaid.copy(alpha = 0.18f) else StatusPending.copy(alpha = 0.18f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = if (stripeConfigured) stringResource(R.string.payout_badge_live_api) else stringResource(R.string.payout_badge_key_needed),
                                                color = if (stripeConfigured) StatusPaid else StatusPending,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text("POST /v1/payouts (method=instant)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text("€0.00", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StatusPaid)
                        }
                    }

                    // Stripe Standard Option
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("option_stripe_standard")
                            .clickable { selectedSpeed = PayoutSpeed.STRIPE_STANDARD },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedSpeed == PayoutSpeed.STRIPE_STANDARD) OceanBlue.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        border = if (selectedSpeed == PayoutSpeed.STRIPE_STANDARD) androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = OceanBlue
                        ) else null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = OceanBlue, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(stringResource(R.string.payout_speed_stripe_standard), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text("POST /v1/payouts (method=standard • 1-2 days)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text("€0.00", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StatusPaid)
                        }
                    }

                    // ING Bank Direct SEPA Option
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("option_ing_sepa_instant")
                            .clickable { selectedSpeed = PayoutSpeed.ING_SEPA_INSTANT },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedSpeed == PayoutSpeed.ING_SEPA_INSTANT) AccentGold.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        border = if (selectedSpeed == PayoutSpeed.ING_SEPA_INSTANT) androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = AccentGold
                        ) else null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AccountBalance, contentDescription = null, tint = AccentGold, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(stringResource(R.string.payout_speed_ing), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Surface(
                                            color = if (ingConfigured) StatusPaid.copy(alpha = 0.18f) else StatusPending.copy(alpha = 0.18f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = if (ingConfigured) stringResource(R.string.payout_badge_ing_api) else stringResource(R.string.payout_badge_key_needed),
                                                color = if (ingConfigured) StatusPaid else StatusPending,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text("POST /payment-initiation/sepa-credit-transfers", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text("€0.00", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StatusPaid)
                        }
                    }

                    // Wero Instant Option
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedSpeed = PayoutSpeed.WERO_INSTANT },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedSpeed == PayoutSpeed.WERO_INSTANT) OceanBlue.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        border = if (selectedSpeed == PayoutSpeed.WERO_INSTANT) androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = OceanBlue
                        ) else null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null, tint = AccentGold, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(stringResource(R.string.payout_speed_wero), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(stringResource(R.string.payout_speed_wero_sub), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text("€0.00", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StatusPaid)
                        }
                    }

                    // SEPA Instant Option
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedSpeed = PayoutSpeed.INSTANT },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedSpeed == PayoutSpeed.INSTANT) OceanBlue.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        border = if (selectedSpeed == PayoutSpeed.INSTANT) androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = OceanBlue
                        ) else null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Bolt, contentDescription = null, tint = OceanBlue, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(stringResource(R.string.payout_speed_sct_inst), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(stringResource(R.string.payout_speed_sct_inst_sub), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text("€0.00", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StatusPaid)
                        }
                    }

                    // Standard SEPA Option
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedSpeed = PayoutSpeed.STANDARD },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedSpeed == PayoutSpeed.STANDARD) OceanBlue.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        border = if (selectedSpeed == PayoutSpeed.STANDARD) androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = OceanBlue
                        ) else null
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(stringResource(R.string.payout_speed_standard), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(stringResource(R.string.payout_speed_standard_sub), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Text("€0.00", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = StatusPaid)
                        }
                    }
                }

                // Beneficiary Target Summary
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = stringResource(R.string.payout_destination_label, beneficiaryBank),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "$beneficiaryIban • $beneficiaryName",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "BIC: $beneficiaryBic • ${if (isStripeSpeed) stringResource(R.string.payout_destination_rail_stripe) else stringResource(R.string.payout_destination_rail_wero)}",
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        )
                    }
                }

                OutlinedTextField(
                    value = referenceText,
                    onValueChange = { referenceText = it },
                    label = { Text(stringResource(R.string.payout_ref_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(enteredAmount, selectedSpeed, referenceText, notesText)
                },
                enabled = isAmountValid,
                colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                modifier = Modifier.testTag("confirm_payout_button")
            ) {
                Text(
                    text = when (selectedSpeed) {
                        PayoutSpeed.STRIPE_INSTANT, PayoutSpeed.STRIPE_STANDARD -> stringResource(R.string.payout_confirm_stripe)
                        PayoutSpeed.ING_SEPA_INSTANT -> stringResource(R.string.payout_confirm_ing)
                        PayoutSpeed.WERO_INSTANT -> stringResource(R.string.payout_confirm_wero)
                        else -> stringResource(R.string.payout_confirm_default)
                    },
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun PayoutDetailDialog(
    payout: PayoutEntity,
    onDismiss: () -> Unit,
    onCancelPayout: () -> Unit,
    onDeletePayout: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    val isCompleted = payout.status.equals(PayoutStatus.COMPLETED.name, ignoreCase = true)
    val isCancellable = payout.status.equals(PayoutStatus.PROCESSING.name, ignoreCase = true) ||
                        payout.status.equals(PayoutStatus.SCHEDULED.name, ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(stringResource(R.string.payout_receipt_title), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("ID: #${payout.id}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Surface(
                    color = if (isCompleted) StatusPaid.copy(alpha = 0.15f) else StatusPending.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = payout.payoutStatus.label,
                        color = if (isCompleted) StatusPaid else StatusPending,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("payout_detail_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Large Amount Banner
                Surface(
                    color = NavyDark,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.payout_receipt_disbursed),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = Formatters.formatCurrency(payout.amount, payout.currency),
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Bolt, contentDescription = null, tint = AccentGold, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(R.string.payout_receipt_zero_fee, payout.speed.label),
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                // Beneficiary & Bank Details
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.payout_receipt_beneficiary), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(payout.ownerName, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.payout_receipt_bank), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(payout.destinationBank, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("IBAN:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(payout.destinationIban, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("BIC / SWIFT:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(payout.destinationBic, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.payout_receipt_initiated), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.formatDate(payout.initiatedAt), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (payout.completedAt != null) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.payout_receipt_completed), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(Formatters.formatDate(payout.completedAt), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.payout_receipt_reference), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(payout.reference, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (!payout.stripePayoutId.isNullOrBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.payout_receipt_stripe_id), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(payout.stripePayoutId, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = OceanBlue)
                            }
                        }
                        if (!payout.stripeBalanceTxId.isNullOrBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.payout_receipt_stripe_tx), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(payout.stripeBalanceTxId, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (!payout.ingTransactionId.isNullOrBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stringResource(R.string.payout_receipt_ing_id), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(payout.ingTransactionId, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AccentGold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isCancellable) {
                    OutlinedButton(
                        onClick = onCancelPayout,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusOverdue)
                    ) {
                        Text(stringResource(R.string.payout_cancel_action))
                    }
                }

                Button(
                    onClick = {
                        clipboardManager.setText(
                            AnnotatedString("Payout ID: ${payout.id}\nAmount: €${payout.amount}\nBeneficiary: ${payout.ownerName}\nBank: ${payout.destinationBank}\nIBAN: ${payout.destinationIban}\nMethod: ${payout.speed.label}\nRef: ${payout.reference}")
                        )
                        Toast.makeText(context, context.getString(R.string.payout_receipt_copied_toast), Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OceanBlue)
                ) {
                    Text(stringResource(R.string.payout_copy_receipt))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

/**
 * Payouts UI section that calculates and displays owner revenue balances based on
 * the 'Order' status and payment history, including a breakdown of pending vs. cleared funds.
 */
@Composable
fun RevenueFundsBreakdownCard(
    metrics: OwnerPayoutMetrics,
    orders: List<Order>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            // Header: Title and Live Settlement Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = OceanBlue.copy(alpha = 0.12f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Payments,
                                contentDescription = "Revenue Balances",
                                tint = OceanBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.payout_rev_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.payout_rev_subtitle),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    color = StatusPaid.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(StatusPaid)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.payout_rev_live_audit),
                            color = StatusPaid,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Gross Revenue & Clearance Ratio Summary Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.payout_rev_gross_label),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatCurrency(metrics.grossRevenueTotal, metrics.currency),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = OceanBlue.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = stringResource(R.string.payout_rev_cleared_pct, metrics.clearanceRatePercent),
                                color = OceanBlue,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Progress clearance split bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(StatusPending.copy(alpha = 0.35f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction = (metrics.clearanceRatePercent / 100f).coerceIn(0.05f, 1f))
                                .height(8.dp)
                                .background(StatusPaid)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(StatusPaid)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.payout_rev_cleared_ready, Formatters.formatCurrency(metrics.availableBalance, metrics.currency)),
                                fontSize = 10.sp,
                                color = StatusPaid,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(StatusPending)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.payout_rev_pending_settle, Formatters.formatCurrency(metrics.pendingFundsBalance, metrics.currency)),
                                fontSize = 10.sp,
                                color = StatusPending,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Two Detailed Cards: Cleared Funds vs. Pending Funds
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Card A: Cleared Funds
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("card_cleared_funds"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = StatusPaid.copy(alpha = 0.08f)
                    ),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(StatusPaid.copy(alpha = 0.3f))
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = StatusPaid,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.payout_rev_cleared_title),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = StatusPaid
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = Formatters.formatCurrency(metrics.availableBalance, metrics.currency),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = StatusPaid
                        )

                        Text(
                            text = stringResource(R.string.payout_rev_withdrawable),
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = StatusPaid.copy(alpha = 0.2f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = stringResource(R.string.payout_rev_store_orders, Formatters.formatCurrency(metrics.clearedOrdersAmount, metrics.currency)),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.payout_rev_paid_completed, metrics.clearedOrdersCount),
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = stringResource(R.string.payout_rev_paid_invoices, Formatters.formatCurrency(metrics.clearedInvoicesAmount, metrics.currency)),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = stringResource(R.string.payout_rev_lifetime_draws, Formatters.formatCurrency(metrics.totalPaidOutLifetime, metrics.currency)),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Card B: Pending Funds
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("card_pending_funds"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = StatusPending.copy(alpha = 0.08f)
                    ),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = androidx.compose.ui.graphics.SolidColor(StatusPending.copy(alpha = 0.3f))
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.HourglassTop,
                                contentDescription = null,
                                tint = StatusPending,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.payout_rev_pending_title),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = StatusPending
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = Formatters.formatCurrency(metrics.pendingFundsBalance, metrics.currency),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = StatusPending
                        )

                        Text(
                            text = stringResource(R.string.payout_rev_awaiting_gateway),
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = StatusPending.copy(alpha = 0.2f))
                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = stringResource(R.string.payout_rev_pending_orders, Formatters.formatCurrency(metrics.pendingOrdersAmount, metrics.currency)),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.payout_rev_awaiting_clearance, metrics.pendingOrdersCount),
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = stringResource(R.string.payout_rev_open_invoices, Formatters.formatCurrency(metrics.pendingInvoicesAmount, metrics.currency)),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = stringResource(R.string.payout_rev_in_transit_draws, Formatters.formatCurrency(metrics.pendingPayoutsAmount, metrics.currency)),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * Order Settlement Ledger displaying store orders with their payment clearance status
 * (PAID / COMPLETED vs. PENDING / PROCESSING).
 */
@Composable
fun OrderSettlementLedgerCard(
    orders: List<Order>,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf("ALL") } // ALL, CLEARED, PENDING

    val clearedOrders = remember(orders) {
        orders.filter { it.status.equals("PAID", ignoreCase = true) || it.status.equals("COMPLETED", ignoreCase = true) }
    }
    val pendingOrders = remember(orders) {
        orders.filter { it.status.equals("PENDING", ignoreCase = true) || it.status.equals("PROCESSING", ignoreCase = true) }
    }

    val displayOrders = remember(orders, selectedTab) {
        when (selectedTab) {
            "CLEARED" -> clearedOrders
            "PENDING" -> pendingOrders
            else -> orders
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.ShoppingBag,
                        contentDescription = null,
                        tint = OceanBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.payout_orders_ledger_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.payout_orders_total_count, orders.size),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Filter chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedTab == "ALL",
                    onClick = { selectedTab = "ALL" },
                    label = { Text(stringResource(R.string.payout_orders_all, orders.size), fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OceanBlue.copy(alpha = 0.15f),
                        selectedLabelColor = OceanBlue
                    ),
                    modifier = Modifier.testTag("chip_filter_orders_all")
                )
                FilterChip(
                    selected = selectedTab == "CLEARED",
                    onClick = { selectedTab = "CLEARED" },
                    label = { Text(stringResource(R.string.payout_orders_cleared, clearedOrders.size), fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StatusPaid.copy(alpha = 0.15f),
                        selectedLabelColor = StatusPaid
                    ),
                    modifier = Modifier.testTag("chip_filter_orders_cleared")
                )
                FilterChip(
                    selected = selectedTab == "PENDING",
                    onClick = { selectedTab = "PENDING" },
                    label = { Text(stringResource(R.string.payout_orders_pending, pendingOrders.size), fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StatusPending.copy(alpha = 0.15f),
                        selectedLabelColor = StatusPending
                    ),
                    modifier = Modifier.testTag("chip_filter_orders_pending")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (displayOrders.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.payout_orders_empty),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    displayOrders.take(6).forEach { order ->
                        val isCleared = order.status.equals("PAID", ignoreCase = true) ||
                                        order.status.equals("COMPLETED", ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("order_ledger_item_${order.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isCleared) StatusPaid.copy(alpha = 0.12f) else StatusPending.copy(alpha = 0.12f),
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isCleared) Icons.Default.CheckCircle else Icons.Default.HourglassTop,
                                                contentDescription = null,
                                                tint = if (isCleared) StatusPaid else StatusPending,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "#${order.id}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = if (isCleared) StatusPaid.copy(alpha = 0.15f) else StatusPending.copy(alpha = 0.15f)
                                            ) {
                                                Text(
                                                    text = if (isCleared) stringResource(R.string.payout_order_cleared_badge) else stringResource(R.string.payout_order_pending_badge),
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isCleared) StatusPaid else StatusPending,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = if (order.customerName.isNotBlank()) order.customerName else stringResource(R.string.payout_order_client_fallback, order.clientID),
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )

                                        Text(
                                            text = stringResource(R.string.payout_order_items_time, order.productIDs.size, Formatters.formatRelativeTime(order.timestamp)),
                                            fontSize = 9.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                        )
                                    }
                                }

                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "€%,.2f".format(Locale.GERMANY, order.amount),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (isCleared) OceanBlue else StatusPending
                                    )
                                    Text(
                                        text = order.status.uppercase(),
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

