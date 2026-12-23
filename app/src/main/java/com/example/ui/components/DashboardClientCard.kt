package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ClientEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.SubscriptionEntity
import com.example.data.model.InvoiceStatus
import com.example.data.model.SubscriptionStatus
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

/**
 * Rich Card component displayed in the Client Stores carousel on the Dashboard.
 * Extracted from DashboardScreen to keep screen modules concise and maintainable.
 */
@Composable
fun DashboardClientCard(
    client: ClientEntity,
    invoices: List<InvoiceEntity>,
    subscriptions: List<SubscriptionEntity>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clientInvoices = remember(invoices, client.id) {
        invoices.filter {
            (it.clientId == client.id || it.clientName.equals(client.name, ignoreCase = true)) &&
                it.invoiceStatus != InvoiceStatus.QUOTE
        }
    }
    val clientSubscriptions = remember(subscriptions, client.id) {
        subscriptions.filter { it.clientId == client.id || it.clientName.equals(client.name, ignoreCase = true) }
    }

    val totalBilled = clientInvoices.sumOf { it.totalAmount }
    val balanceDue = clientInvoices.sumOf { it.balanceDue }
    val overdueCount = clientInvoices.count { it.invoiceStatus == InvoiceStatus.OVERDUE }
    val pendingCount = clientInvoices.count { it.invoiceStatus == InvoiceStatus.PENDING }
    val paidCount = clientInvoices.count { it.invoiceStatus == InvoiceStatus.PAID }
    val activeSubsCount = clientSubscriptions.count { it.subscriptionStatus == SubscriptionStatus.ACTIVE }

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

            Text(
                text = client.name,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = if (client.contactPerson.isNotBlank()) client.contactPerson else client.id,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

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
