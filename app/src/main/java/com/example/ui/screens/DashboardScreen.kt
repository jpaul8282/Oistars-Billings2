package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.widget.Toast
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ClientEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.model.BusinessProfile
import com.example.data.model.InvoiceItem
import com.example.data.model.Order
import com.example.data.service.StripePublishableConfigState
import com.example.ui.components.Formatters
import com.example.ui.components.MetricStatCard
import com.example.ui.components.RevenueChart
import com.example.ui.components.QuickCreateInvoiceDialog
import com.example.ui.screens.ClientDetailModal
import com.example.ui.theme.AccentGold
import com.example.ui.theme.NavyDark
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusDraft
import com.example.ui.theme.StatusDraftBg
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusOverdueBg
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPaidBg
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingBg
import com.example.ui.viewmodel.FinancialMetrics

@Composable
fun DashboardScreen(
    metrics: FinancialMetrics,
    recentInvoices: List<InvoiceEntity>,
    activeSubscriptions: List<SubscriptionEntity>,
    clients: List<ClientEntity>,
    orders: List<Order> = emptyList(),
    realtimeOrderAlert: String? = null,
    onDismissOrderAlert: () -> Unit = {},
    onNavigateToInvoices: () -> Unit,
    onNavigateToClients: () -> Unit,
    onNavigateToSubscriptions: () -> Unit,
    onNavigateToPayouts: (() -> Unit)? = null,
    onNavigateToStore: (() -> Unit)? = null,
    ownerAvailableBalance: Double = 0.0,
    onMarkAsPaid: (InvoiceEntity) -> Unit,
    onRecordPayment: (InvoiceEntity, Double, String, String, String) -> Unit,
    onDeleteInvoice: (InvoiceEntity) -> Unit,
    onGenerateFromSubscription: (SubscriptionEntity) -> Unit,
    onSaveInvoice: (
        clientId: String,
        clientName: String,
        clientEmail: String,
        items: List<InvoiceItem>,
        paymentTerms: String,
        notes: String,
        status: String,
        currency: String
    ) -> Unit,
    modifier: Modifier = Modifier,
    stripePublishableState: StripePublishableConfigState = StripePublishableConfigState(),
    onPayInvoiceWithStripe: ((InvoiceEntity) -> Unit)? = null,
    businessProfile: BusinessProfile = BusinessProfile()
) {
    var showQuickCreateDialog by remember { mutableStateOf(false) }
    var showCreateInvoiceSheet by remember { mutableStateOf(false) }
    var selectedInvoiceForDetail by remember { mutableStateOf<InvoiceEntity?>(null) }
    var selectedClientForDetail by remember { mutableStateOf<ClientEntity?>(null) }
    var preselectedClientForInvoice by remember { mutableStateOf<ClientEntity?>(null) }

    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 600.dp

        Column(
            modifier = Modifier
                .widthIn(max = 1120.dp)
                .fillMaxSize()
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            val heroCard: @Composable (Modifier) -> Unit = { cardModifier ->
            // Platform Hero Banner with Primary Financial Metrics
            Card(
                modifier = cardModifier
                    .testTag("dashboard_hero_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = NavyDark
                ),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                        Column {
                            Text(
                                text = "OISTARS BILLINGS PLATFORM",
                                color = Color(0xFFFF8F47),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.2.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Financial Overview",
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Surface(
                            color = Color.White.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(StatusPaid)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${metrics.collectionRatePercent}% Collected",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "Total Invoiced Revenue",
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 13.sp
                            )
                            Text(
                                text = Formatters.formatCurrency(metrics.totalInvoiced),
                                color = Color.White,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("dashboard_total_revenue_text")
                            )
                        }

                        Button(
                            onClick = { showQuickCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = OceanBlue,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("dashboard_new_invoice_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New Invoice", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
            }

            val payoutCard: @Composable (Modifier) -> Unit = { cardModifier ->
            // Owner Payouts & Settlement Section (Bankwire & Wero)
            Card(
                modifier = cardModifier
                    .testTag("dashboard_owner_payout_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    // Header Row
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
                                        contentDescription = "Payouts",
                                        tint = OceanBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Owner Payouts & Settlement",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "Bankwire via Wero (EPI) & SEPA Instant",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            color = OceanBlue.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null, tint = OceanBlue, modifier = Modifier.size(12.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "WERO INSTANT",
                                    color = OceanBlue,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Available Balance Highlight Box
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = NavyDark
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "AVAILABLE FOR WITHDRAWAL",
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = Formatters.formatCurrency(ownerAvailableBalance),
                                    color = Color.White,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Surface(
                                color = StatusPaid.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Instant 0% Fee",
                                    color = StatusPaid,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Destination Bank Account Row
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    tint = StatusPaid,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = businessProfile.billingOwnerName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.testTag("dashboard_payout_beneficiary_text")
                                    )
                                    Text(
                                        text = "${businessProfile.bankName} • ${businessProfile.formattedIban}",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = "BIC: ${businessProfile.normalizedBic} • EPI/Wero Active",
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(businessProfile.normalizedIban))
                                    Toast.makeText(context, "IBAN ${businessProfile.normalizedIban} copied to clipboard", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("btn_dashboard_copy_iban")
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy IBAN",
                                    tint = OceanBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onNavigateToPayouts != null) {
                            Button(
                                onClick = onNavigateToPayouts,
                                colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .testTag("btn_dashboard_manage_payouts")
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Withdraw via Wero", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = onNavigateToPayouts,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(0.9f)
                                    .testTag("btn_dashboard_payout_history")
                            ) {
                                Text("View Payouts", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            }

            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    heroCard(Modifier.weight(1f))
                    payoutCard(Modifier.weight(1f))
                }
            } else {
                heroCard(Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(14.dp))
                payoutCard(Modifier.fillMaxWidth())
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Cash Flow Visual Health Bar
            val total = (metrics.totalPaid + metrics.totalOutstanding).coerceAtLeast(1.0)
            val paidFraction = (metrics.totalPaid / total).toFloat().coerceIn(0f, 1f)
            val overdueFraction = (metrics.totalOverdue / total).toFloat().coerceIn(0f, 1f)
            val pendingFraction = ((metrics.totalOutstanding - metrics.totalOverdue).coerceAtLeast(0.0) / total).toFloat().coerceIn(0f, 1f)

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Cash Flow Health",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    // Multi-color Progress bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        if (paidFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(paidFraction.coerceAtLeast(0.01f))
                                    .height(10.dp)
                                    .background(StatusPaid)
                            )
                        }
                        if (pendingFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(pendingFraction.coerceAtLeast(0.01f))
                                    .height(10.dp)
                                    .background(StatusPending)
                            )
                        }
                        if (overdueFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(overdueFraction.coerceAtLeast(0.01f))
                                    .height(10.dp)
                                    .background(StatusOverdue)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(StatusPaid))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Paid: ${Formatters.formatCurrency(metrics.totalPaid)}", fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(StatusPending))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pending: ${Formatters.formatCurrency(metrics.totalOutstanding - metrics.totalOverdue)}", fontSize = 11.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(StatusOverdue))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Overdue: ${Formatters.formatCurrency(metrics.totalOverdue)}", fontSize = 11.sp, color = StatusOverdue)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Metric Stat Cards Grid (2x2 on phones, 4-across on tablets/foldables)
            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricStatCard(
                        title = "Revenue Collected",
                        amount = metrics.totalPaid,
                        icon = Icons.Default.CheckCircle,
                        iconColor = StatusPaid,
                        subtitle = "${metrics.paidInvoicesCount} invoices settled",
                        modifier = Modifier.weight(1f).testTag("dashboard_stat_revenue_collected")
                    )

                    MetricStatCard(
                        title = "Outstanding Balance",
                        amount = metrics.totalOutstanding,
                        icon = Icons.Default.HourglassEmpty,
                        iconColor = StatusPending,
                        subtitle = "${metrics.pendingInvoicesCount + metrics.overdueInvoicesCount} awaiting payment",
                        modifier = Modifier.weight(1f).testTag("dashboard_stat_outstanding")
                    )

                    MetricStatCard(
                        title = "Monthly MRR",
                        amount = metrics.monthlyRecurringRevenue,
                        icon = Icons.Default.Autorenew,
                        iconColor = OceanBlue,
                        subtitle = "${metrics.activeSubscriptionsCount} active subscriptions",
                        modifier = Modifier.weight(1f).testTag("dashboard_stat_mrr")
                    )

                    MetricStatCard(
                        title = "Overdue Balances",
                        amount = metrics.totalOverdue,
                        icon = Icons.Default.Warning,
                        iconColor = StatusOverdue,
                        subtitle = "${metrics.overdueInvoicesCount} invoices past due",
                        modifier = Modifier.weight(1f).testTag("dashboard_stat_overdue")
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricStatCard(
                        title = "Revenue Collected",
                        amount = metrics.totalPaid,
                        icon = Icons.Default.CheckCircle,
                        iconColor = StatusPaid,
                        subtitle = "${metrics.paidInvoicesCount} invoices settled",
                        modifier = Modifier.weight(1f).testTag("dashboard_stat_revenue_collected")
                    )

                    MetricStatCard(
                        title = "Outstanding Balance",
                        amount = metrics.totalOutstanding,
                        icon = Icons.Default.HourglassEmpty,
                        iconColor = StatusPending,
                        subtitle = "${metrics.pendingInvoicesCount + metrics.overdueInvoicesCount} awaiting payment",
                        modifier = Modifier.weight(1f).testTag("dashboard_stat_outstanding")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricStatCard(
                        title = "Monthly MRR",
                        amount = metrics.monthlyRecurringRevenue,
                        icon = Icons.Default.Autorenew,
                        iconColor = OceanBlue,
                        subtitle = "${metrics.activeSubscriptionsCount} active subscriptions",
                        modifier = Modifier.weight(1f).testTag("dashboard_stat_mrr")
                    )

                    MetricStatCard(
                        title = "Overdue Balances",
                        amount = metrics.totalOverdue,
                        icon = Icons.Default.Warning,
                        iconColor = StatusOverdue,
                        subtitle = "${metrics.overdueInvoicesCount} invoices past due",
                        modifier = Modifier.weight(1f).testTag("dashboard_stat_overdue")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Real-time Firestore Order update notification banner
            AnimatedVisibility(
                visible = realtimeOrderAlert != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    color = OceanBlue.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("dashboard_realtime_order_alert")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("⚡", fontSize = 14.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = realtimeOrderAlert ?: "",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OceanBlue
                            )
                        }
                        IconButton(
                            onClick = onDismissOrderAlert
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Monthly Revenue & Payments Trend Line Chart with Firestore Orders & Invoices Integration
            RevenueChart(
                orders = orders,
                invoices = recentInvoices,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Quick Navigation Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onNavigateToInvoices,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Invoices", fontSize = 12.sp)
                }

                FilledTonalButton(
                    onClick = onNavigateToClients,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Stores (${clients.size})", fontSize = 12.sp)
                }

                FilledTonalButton(
                    onClick = onNavigateToSubscriptions,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Retainers", fontSize = 12.sp)
                }

                if (onNavigateToStore != null) {
                    FilledTonalButton(
                        onClick = onNavigateToStore,
                        modifier = Modifier.weight(1f).testTag("dashboard_btn_open_store"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Store", fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Client Stores Directory Section (Selectable from Dashboard)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Client Stores & Accounts",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Select any store to view billing ledger, contacts & retainers",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onNavigateToClients,
                    modifier = Modifier.testTag("dashboard_view_all_stores_btn")
                ) {
                    Text("All Stores (${clients.size})", fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (clients.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No client stores registered yet",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_clients_row")
                ) {
                    items(clients, key = { it.id }) { client ->
                        DashboardClientCard(
                            client = client,
                            invoices = recentInvoices,
                            subscriptions = activeSubscriptions,
                            onClick = { selectedClientForDetail = client }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Active Subscriptions Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Active Subscriptions",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${metrics.activeSubscriptionsCount} active • ${Formatters.formatCurrency(metrics.monthlyRecurringRevenue)}/mo MRR",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onNavigateToSubscriptions) {
                    Text("View All (${activeSubscriptions.size})", fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (activeSubscriptions.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "No active subscriptions yet",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Set up recurring retainers for clients to automate monthly billing.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = onNavigateToSubscriptions) {
                            Text("Add Recurring Retainer", fontSize = 12.sp)
                        }
                    }
                }
            } else {
                activeSubscriptions.take(3).forEach { sub ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sub.clientName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = OceanBlue,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable {
                                            val cl = clients.find { it.id == sub.clientId || it.name.equals(sub.clientName, ignoreCase = true) }
                                            cl?.let { selectedClientForDetail = it }
                                        }
                                )
                                Text(sub.planName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = "Next: ${Formatters.formatShortDate(sub.nextBillingDate)} • ${Formatters.formatCurrency(sub.amount, sub.currency)} / ${sub.billingInterval.label.lowercase()}",
                                    fontSize = 11.sp,
                                    color = OceanBlue
                                )
                            }

                            OutlinedButton(
                                onClick = { onGenerateFromSubscription(sub) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Bill Now", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Recent Invoices Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Invoices",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onNavigateToInvoices) {
                    Text("See All (${recentInvoices.size})", fontSize = 12.sp)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recentInvoices.take(4).forEach { invoice ->
                    InvoiceListItemCard(
                        invoice = invoice,
                        onClick = { selectedInvoiceForDetail = invoice },
                        onMarkAsPaid = { onMarkAsPaid(invoice) },
                        onSelectClient = { clientId ->
                            val cl = clients.find { it.id == clientId || it.name.equals(invoice.clientName, ignoreCase = true) }
                            cl?.let { selectedClientForDetail = it }
                        },
                        businessProfile = businessProfile
                    )
                }
            }

            // Bottom spacer so content can scroll past the FAB
            Spacer(modifier = Modifier.height(88.dp))
        }

        // Floating Action Button (FAB) to quickly create a new invoice for a client
        ExtendedFloatingActionButton(
            onClick = { showQuickCreateDialog = true },
            icon = {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            },
            text = {
                Text(
                    text = "New Invoice",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            },
            containerColor = OceanBlue,
            contentColor = Color.White,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 16.dp)
                .testTag("dashboard_create_invoice_fab")
        )
    }

    // Quick Create Invoice Dialog
    if (showQuickCreateDialog) {
        QuickCreateInvoiceDialog(
            clients = clients,
            onDismiss = { showQuickCreateDialog = false },
            onSaveInvoice = { clientId, clientName, clientEmail, items, paymentTerms, notes, status, currency ->
                onSaveInvoice(clientId, clientName, clientEmail, items, paymentTerms, notes, status, currency)
                showQuickCreateDialog = false
            },
            onOpenFullEditor = {
                showQuickCreateDialog = false
                showCreateInvoiceSheet = true
            }
        )
    }

    // Modal sheet for advanced multi-item invoice creation
    if (showCreateInvoiceSheet) {
        CreateInvoiceSheet(
            clients = clients,
            preselectedClient = preselectedClientForInvoice,
            onDismiss = {
                showCreateInvoiceSheet = false
                preselectedClientForInvoice = null
            },
            onSaveInvoice = { clientId, clientName, clientEmail, items, paymentTerms, notes, status, currency ->
                onSaveInvoice(clientId, clientName, clientEmail, items, paymentTerms, notes, status, currency)
                showCreateInvoiceSheet = false
                preselectedClientForInvoice = null
            }
        )
    }

    selectedInvoiceForDetail?.let { inv ->
        InvoiceDetailSheet(
            invoice = inv,
            onDismiss = { selectedInvoiceForDetail = null },
            onMarkAsPaid = {
                onMarkAsPaid(it)
                selectedInvoiceForDetail = null
            },
            onRecordPayment = { invoice, amount, method, ref, notes ->
                onRecordPayment(invoice, amount, method, ref, notes)
                selectedInvoiceForDetail = null
            },
            onDelete = {
                onDeleteInvoice(it)
                selectedInvoiceForDetail = null
            },
            stripePublishableState = stripePublishableState,
            onPayWithStripe = onPayInvoiceWithStripe?.let { payHandler ->
                { invoice ->
                    payHandler(invoice)
                    selectedInvoiceForDetail = null
                }
            },
            businessProfile = businessProfile
        )
    }

    // Modal detailed view triggered when a client is selected from the dashboard
    selectedClientForDetail?.let { client ->
        ClientDetailModal(
            client = client,
            invoices = recentInvoices,
            subscriptions = activeSubscriptions,
            onDismiss = { selectedClientForDetail = null },
            onCreateInvoiceForClient = { cl ->
                selectedClientForDetail = null
                preselectedClientForInvoice = cl
                showCreateInvoiceSheet = true
            },
            onViewInvoiceDetail = { inv ->
                selectedInvoiceForDetail = inv
            },
            onMarkInvoiceAsPaid = { inv ->
                onMarkAsPaid(inv)
            },
            onBillSubscriptionNow = { sub ->
                onGenerateFromSubscription(sub)
            }
        )
    }
}

/**
 * Rich Card component displayed in the Client Stores carousel on the Dashboard.
 * Tapping triggers the ClientDetailModal.
 */
@Composable
private fun DashboardClientCard(
    client: ClientEntity,
    invoices: List<InvoiceEntity>,
    subscriptions: List<SubscriptionEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clientInvoices = remember(invoices, client.id) {
        invoices.filter { it.clientId == client.id || it.clientName.equals(client.name, ignoreCase = true) }
    }
    val clientSubscriptions = remember(subscriptions, client.id) {
        subscriptions.filter { it.clientId == client.id || it.clientName.equals(client.name, ignoreCase = true) }
    }

    val totalBilled = clientInvoices.sumOf { it.totalAmount }
    val balanceDue = clientInvoices.sumOf { it.balanceDue }
    val overdueCount = clientInvoices.count { it.invoiceStatus == com.example.data.model.InvoiceStatus.OVERDUE }
    val pendingCount = clientInvoices.count { it.invoiceStatus == com.example.data.model.InvoiceStatus.PENDING }
    val paidCount = clientInvoices.count { it.invoiceStatus == com.example.data.model.InvoiceStatus.PAID }
    val activeSubsCount = clientSubscriptions.count { it.subscriptionStatus == com.example.data.model.SubscriptionStatus.ACTIVE }

    val initials = client.name
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercase() }
        .joinToString("")
        .ifBlank { "CL" }

    Card(
        modifier = modifier
            .width(220.dp)
            .clickable { onClick() }
            .testTag("dashboard_client_card_${client.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Header: Avatar & Health Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = NavyDark,
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = initials,
                            color = AccentGold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = when {
                        overdueCount > 0 -> StatusOverdueBg
                        pendingCount > 0 -> StatusPendingBg
                        paidCount > 0 -> StatusPaidBg
                        else -> StatusDraftBg
                    }
                ) {
                    Text(
                        text = when {
                            overdueCount > 0 -> "OVERDUE ($overdueCount)"
                            pendingCount > 0 -> "PENDING"
                            paidCount > 0 -> "ALL SETTLED"
                            else -> "NEW"
                        },
                        color = when {
                            overdueCount > 0 -> StatusOverdue
                            pendingCount > 0 -> StatusPending
                            paidCount > 0 -> StatusPaid
                            else -> StatusDraft
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Store Name & Contact
            Text(
                text = client.name,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )

            Text(
                text = if (client.contactPerson.isNotBlank()) client.contactPerson else client.id,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Financial Summary Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Total Invoiced",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = Formatters.formatCurrency(totalBilled, client.currency),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (balanceDue > 0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Due",
                            fontSize = 10.sp,
                            color = if (overdueCount > 0) StatusOverdue else StatusPending
                        )
                        Text(
                            text = Formatters.formatCurrency(balanceDue, client.currency),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (overdueCount > 0) StatusOverdue else StatusPending
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Footer Tags: Retainers & Invoices count
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Receipt,
                            contentDescription = null,
                            modifier = Modifier.size(10.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "${clientInvoices.size} inv",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (activeSubsCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = OceanBlue.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Autorenew,
                                contentDescription = null,
                                modifier = Modifier.size(10.dp),
                                tint = OceanBlue
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "$activeSubsCount retainer",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OceanBlue
                            )
                        }
                    }
                }
            }
        }
    }
}
