package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.InvoiceEntity
import com.example.data.model.InvoiceStatus
import com.example.ui.theme.NavyDark
import com.example.ui.theme.NavyLight
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusDraft
import com.example.ui.theme.StatusDraftBg
import com.example.ui.theme.StatusDraftDark
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusOverdueBg
import com.example.ui.theme.StatusOverdueDark
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPaidBg
import com.example.ui.theme.StatusPaidDark
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingDark
import kotlin.math.abs

/**
 * Reusable Invoice Preview Card designed specifically for the High Density UI system.
 * Displays dynamic billing information including client avatar, payment status badges,
 * item breakdown, balance calculations, and expandable quick actions.
 */
@Composable
fun InvoicePreviewCard(
    invoice: InvoiceEntity,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onMarkAsPaid: (() -> Unit)? = null,
    onRecordPayment: (() -> Unit)? = null,
    onExportPdf: ((InvoiceEntity) -> Unit)? = null,
    showExpandableDetails: Boolean = true,
    initialExpanded: Boolean = false
) {
    var isExpanded by remember { mutableStateOf(initialExpanded) }
    var showExportPdfDialog by remember { mutableStateOf(false) }
    val rotationAngle by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "expand_rotation"
    )

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // ING.nl inspired color mapping for initial avatars (dark-mode safe translucent tints)
    val avatarColors = if (isDark) {
        listOf(
            Color(0xFFFF9B5E) to Color(0xFFFF6200).copy(alpha = 0.22f),
            Color(0xFFBAC3FF) to Color(0xFF6366F1).copy(alpha = 0.24f),
            Color(0xFF93C5FD) to Color(0xFF3B82F6).copy(alpha = 0.22f),
            Color(0xFF5EEAD4) to Color(0xFF007B83).copy(alpha = 0.28f),
            StatusPaidDark to StatusPaidDark.copy(alpha = 0.20f)
        )
    } else {
        listOf(
            OceanBlue to Color(0xFFFFF1E8),
            NavyDark to Color(0xFFE9EBF8),
            NavyLight to Color(0xFFEEEFFF),
            Color(0xFF007B83) to Color(0xFFE0F4F5),
            Color(0xFF059669) to Color(0xFFD1FAE5)
        )
    }
    val colorIndex = abs(invoice.clientName.hashCode()) % avatarColors.size
    val (avatarTextColor, avatarBgColor) = avatarColors[colorIndex]
    val clientInitial = invoice.clientName.trim().firstOrNull()?.uppercase() ?: "I"

    // High Density Status Badge Colors
    val (statusTextColor, statusBgColor) = if (isDark) {
        when (invoice.invoiceStatus) {
            InvoiceStatus.PAID -> StatusPaidDark to StatusPaidDark.copy(alpha = 0.20f)
            InvoiceStatus.PENDING -> StatusPendingDark to StatusPendingDark.copy(alpha = 0.20f)
            InvoiceStatus.OVERDUE -> StatusOverdueDark to StatusOverdueDark.copy(alpha = 0.20f)
            InvoiceStatus.DRAFT -> StatusDraftDark to StatusDraftDark.copy(alpha = 0.18f)
            InvoiceStatus.QUOTE -> Color(0xFF93C5FD) to OceanBlue.copy(alpha = 0.22f)
            InvoiceStatus.CREDIT_NOTE -> Color(0xFFC4B5FD) to Color(0xFF7C3AED).copy(alpha = 0.24f)
        }
    } else {
        when (invoice.invoiceStatus) {
            InvoiceStatus.PAID -> StatusPaid to StatusPaidBg
            InvoiceStatus.PENDING -> StatusPending to StatusPendingBg
            InvoiceStatus.OVERDUE -> StatusOverdue to StatusOverdueBg
            InvoiceStatus.DRAFT -> StatusDraft to StatusDraftBg
            InvoiceStatus.QUOTE -> OceanBlue to OceanBlue.copy(alpha = 0.12f)
            InvoiceStatus.CREDIT_NOTE -> Color(0xFF6D28D9) to Color(0xFFEDE9FE)
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable { onClick() }
                else Modifier
            )
            .testTag("invoice_preview_card_${invoice.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            // Top Row: Client Avatar + Info and Amount + Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Client Info Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(avatarBgColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = clientInitial,
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = avatarTextColor
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Text(
                            text = invoice.clientName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = invoice.id,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = " • ${Formatters.formatShortDate(invoice.issueDate)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Price & Status Badge
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.formatCurrency(invoice.totalAmount, invoice.currency),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        color = statusBgColor,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = invoice.invoiceStatus.label,
                            color = statusTextColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Line Item Preview or Summary
            val firstItem = invoice.items.firstOrNull()
            if (firstItem != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = firstItem.description,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    if (invoice.items.size > 1) {
                        Text(
                            text = "+${invoice.items.size - 1} item${if (invoice.items.size > 2) "s" else ""}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }

            // Dynamic Billing Info Meta Row (Due Date, Balance, Terms)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Due Date / Balance Info
                if (invoice.invoiceStatus == InvoiceStatus.PAID) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF006E1C),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Paid in full (${invoice.paymentTerms})",
                            fontSize = 11.sp,
                            color = Color(0xFF006E1C),
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (invoice.invoiceStatus == InvoiceStatus.OVERDUE) Icons.Default.Warning else Icons.Default.Schedule,
                            contentDescription = null,
                            tint = if (invoice.invoiceStatus == InvoiceStatus.OVERDUE) StatusOverdue else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Due: ${Formatters.formatShortDate(invoice.dueDate)}",
                            fontSize = 11.sp,
                            color = if (invoice.invoiceStatus == InvoiceStatus.OVERDUE) StatusOverdue else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (invoice.invoiceStatus == InvoiceStatus.OVERDUE) FontWeight.Bold else FontWeight.Normal
                        )
                        if (invoice.balanceDue > 0 && invoice.balanceDue < invoice.totalAmount) {
                            Text(
                                text = " (${Formatters.formatCurrency(invoice.balanceDue, invoice.currency)} left)",
                                fontSize = 11.sp,
                                color = StatusPending,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Quick PDF Export & Details Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (onExportPdf != null) onExportPdf(invoice)
                            else showExportPdfDialog = true
                        },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("preview_quick_pdf_btn_${invoice.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = "Export PDF",
                            modifier = Modifier.size(15.dp),
                            tint = OceanBlue
                        )
                    }

                    if (showExpandableDetails) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { isExpanded = !isExpanded }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isExpanded) "Less" else "Details",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                imageVector = Icons.Default.ExpandMore,
                                contentDescription = "Expand details",
                                modifier = Modifier
                                    .size(16.dp)
                                    .rotate(rotationAngle),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Expandable dynamic invoice details
            if (showExpandableDetails) {
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                    ) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                            thickness = 1.dp
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        // Full items breakdown
                        invoice.items.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${item.quantity.toInt()}x ${item.description}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = Formatters.formatCurrency(item.totalAmount, invoice.currency),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Subtotal & VAT Breakdown
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Subtotal:", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                Formatters.formatCurrency(invoice.subtotal, invoice.currency),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val vatPct = if (invoice.subtotal > 0.0) ((invoice.taxTotal / invoice.subtotal) * 100).toInt() else 21
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("VAT / Tax ($vatPct%):", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                Formatters.formatCurrency(invoice.taxTotal, invoice.currency),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (invoice.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Notes: ${invoice.notes}",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }

                        // Action Buttons Row
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (onExportPdf != null) onExportPdf(invoice)
                                    else showExportPdfDialog = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("preview_export_pdf_btn_${invoice.id}"),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = OceanBlue
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Export PDF", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = OceanBlue)
                            }

                            if (invoice.invoiceStatus != InvoiceStatus.PAID &&
                                invoice.invoiceStatus != InvoiceStatus.DRAFT &&
                                invoice.invoiceStatus != InvoiceStatus.QUOTE &&
                                invoice.invoiceStatus != InvoiceStatus.CREDIT_NOTE &&
                                onMarkAsPaid != null
                            ) {
                                Button(
                                    onClick = onMarkAsPaid,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = OceanBlue
                                    ),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = Color.White
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Mark Paid", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (onRecordPayment != null && invoice.balanceDue > 0) {
                                OutlinedButton(
                                    onClick = onRecordPayment,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Payment,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Payment", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            if (onClick != null) {
                                TextButton(
                                    onClick = onClick,
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text("Full View →", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExportPdfDialog) {
        ExportPdfDialog(
            invoice = invoice,
            onDismissRequest = { showExportPdfDialog = false }
        )
    }
}
