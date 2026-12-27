package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.InvoiceEntity
import com.example.data.model.BusinessProfile
import com.example.data.model.InvoiceStatus
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.oistars.billings.R

@Composable
fun InvoiceListItemCard(
    invoice: InvoiceEntity,
    onClick: () -> Unit,
    onMarkAsPaid: () -> Unit,
    onSelectClient: ((String) -> Unit)? = null,
    onPayWithStripe: (() -> Unit)? = null,
    onConvertQuoteToInvoice: (() -> Unit)? = null,
    businessProfile: BusinessProfile = BusinessProfile(),
    modifier: Modifier = Modifier
) {
    var showExportPdf by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("invoice_card_${invoice.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = invoice.id,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "• ${Formatters.formatShortDate(invoice.issueDate)}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                StatusBadge(status = invoice.invoiceStatus)
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = if (onSelectClient != null) {
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { onSelectClient(invoice.clientId) }
                } else Modifier
            ) {
                Text(
                    text = invoice.clientName,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = if (onSelectClient != null) OceanBlue else MaterialTheme.colorScheme.onSurface
                )
                if (onSelectClient != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.Business,
                        contentDescription = null,
                        tint = OceanBlue.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            val firstItem = invoice.items.firstOrNull()?.description
            if (!firstItem.isNullOrBlank()) {
                Text(
                    text = if (invoice.items.size > 1) {
                        stringResource(R.string.invoice_items_more, firstItem, invoice.items.size - 1)
                    } else firstItem,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = Formatters.formatCurrency(invoice.totalAmount, invoice.currency),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    when {
                        invoice.invoiceStatus == InvoiceStatus.QUOTE -> {
                            Text(
                                text = stringResource(R.string.quote_valid_until, Formatters.formatShortDate(invoice.dueDate)),
                                fontSize = 11.sp,
                                color = OceanBlue,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        invoice.balanceDue > 0 && invoice.invoiceStatus != InvoiceStatus.DRAFT && invoice.invoiceStatus != InvoiceStatus.CREDIT_NOTE -> {
                            Text(
                                text = stringResource(
                                    R.string.invoice_due_left,
                                    Formatters.formatShortDate(invoice.dueDate),
                                    Formatters.formatCurrency(invoice.balanceDue, invoice.currency)
                                ),
                                fontSize = 11.sp,
                                color = if (invoice.invoiceStatus == InvoiceStatus.OVERDUE) StatusOverdue else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (invoice.invoiceStatus == InvoiceStatus.OVERDUE) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { showExportPdf = true },
                        modifier = Modifier.testTag("invoice_card_pdf_btn_${invoice.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = stringResource(R.string.action_export_pdf),
                            tint = OceanBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (invoice.invoiceStatus == InvoiceStatus.QUOTE && onConvertQuoteToInvoice != null) {
                        Button(
                            onClick = onConvertQuoteToInvoice,
                            colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("invoice_convert_quote_${invoice.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Transform,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_convert_to_invoice),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    } else if (invoice.invoiceStatus == InvoiceStatus.PENDING || invoice.invoiceStatus == InvoiceStatus.OVERDUE) {
                        if (onPayWithStripe != null) {
                            TextButton(
                                onClick = onPayWithStripe,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("invoice_card_stripe_pay_${invoice.id}")
                            ) {
                                Icon(Icons.Default.CreditCard, contentDescription = null, tint = OceanBlue, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.action_pay_stripe), fontSize = 12.sp, color = OceanBlue, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        TextButton(
                            onClick = onMarkAsPaid,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusPaid, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.action_mark_paid), fontSize = 12.sp, color = StatusPaid)
                        }
                    }

                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForwardIos,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }

    if (showExportPdf) {
        ExportPdfDialog(
            invoice = invoice,
            onDismissRequest = { showExportPdf = false },
            businessProfile = businessProfile
        )
    }
}
