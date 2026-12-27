package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AssignmentReturn
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Transform
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.util.BillingLogoManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.InvoiceEntity
import com.example.data.model.BusinessProfile
import com.example.data.model.InvoiceStatus
import com.example.data.service.InvoiceCommunicationTone
import com.example.data.service.StripePublishableConfigState
import com.example.ui.components.AiCommunicationGeneratorDialog
import com.example.ui.components.ExportPdfDialog
import com.example.ui.components.Formatters
import com.example.ui.components.RecordPaymentDialog
import com.example.ui.components.StatusBadge
import com.example.ui.theme.NavyDark
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.util.InvoiceCsvExporter
import com.example.util.SepaQrCodeGenerator
import com.oistars.billings.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoiceDetailSheet(
    invoice: InvoiceEntity,
    onDismiss: () -> Unit,
    onMarkAsPaid: (InvoiceEntity) -> Unit,
    onRecordPayment: (InvoiceEntity, Double, String, String, String) -> Unit,
    onDelete: (InvoiceEntity) -> Unit,
    stripePublishableState: StripePublishableConfigState = StripePublishableConfigState(),
    onPayWithStripe: ((InvoiceEntity) -> Unit)? = null,
    businessProfile: BusinessProfile = BusinessProfile(),
    onConvertQuoteToInvoice: ((InvoiceEntity) -> Unit)? = null,
    onDuplicateInvoice: ((InvoiceEntity) -> Unit)? = null,
    onCreateCreditNote: ((InvoiceEntity) -> Unit)? = null
) {
    val context = LocalContext.current
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showCreditNoteConfirm by remember { mutableStateOf(false) }
    var showExportPdfDialog by remember { mutableStateOf(false) }
    var showAiCommDialog by remember { mutableStateOf(false) }
    val logoBitmap = remember(businessProfile.logoPath) {
        BillingLogoManager.loadLogoBitmap(businessProfile.logoPath)
    }

    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = bottomSheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .background(MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = when (invoice.invoiceStatus) {
                            InvoiceStatus.QUOTE -> stringResource(R.string.quote_details_title)
                            InvoiceStatus.CREDIT_NOTE -> stringResource(R.string.credit_note_details_title)
                            else -> stringResource(R.string.invoice_details_title)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = invoice.id,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(status = invoice.invoiceStatus)
                    Spacer(modifier = Modifier.width(4.dp))
                    IconButton(
                        onClick = { showExportPdfDialog = true },
                        modifier = Modifier.testTag("detail_header_export_pdf_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = "Export PDF",
                            tint = OceanBlue
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Printable Invoice Preview Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Issuer & Brand Info
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (logoBitmap != null) {
                                Image(
                                    bitmap = logoBitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.settings_logo_title),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                            Column {
                                Text(
                                    text = "OISTARS BILLINGS",
                                    fontWeight = FontWeight.Black,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = "${businessProfile.legalName}\n${businessProfile.businessAddress}\nKvK: ${businessProfile.kvkNumber} • VAT: ${businessProfile.vatNumber}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "ISSUE DATE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatDate(invoice.issueDate),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "DUE DATE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = Formatters.formatDate(invoice.dueDate),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (invoice.invoiceStatus == InvoiceStatus.OVERDUE) StatusOverdue else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(12.dp))

                    // Billed To Client
                    Text(
                        text = "BILLED TO",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = invoice.clientName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    if (invoice.clientEmail.isNotBlank()) {
                        Text(
                            text = invoice.clientEmail,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Items List Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "ITEM DESCRIPTION", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(2f))
                        Text(text = "QTY", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.6f))
                        Text(text = "PRICE", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f))
                        Text(text = "TOTAL", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f))
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Line Items
                    invoice.items.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(2f)) {
                                Text(text = item.description, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "VAT ${item.taxRate.toInt()}%",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString(),
                                fontSize = 12.sp,
                                modifier = Modifier.weight(0.6f)
                            )
                            Text(
                                text = Formatters.formatCurrency(item.unitPrice, invoice.currency),
                                fontSize = 12.sp,
                                modifier = Modifier.weight(0.9f)
                            )
                            Text(
                                text = Formatters.formatCurrency(item.totalAmount, invoice.currency),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(0.9f)
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Totals Calculation Block
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 60.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Subtotal", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.formatCurrency(invoice.subtotal, invoice.currency), fontSize = 12.sp)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("VAT / Taxes", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(Formatters.formatCurrency(invoice.taxTotal, invoice.currency), fontSize = 12.sp)
                        }
                        if (invoice.discountTotal > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Discount", fontSize = 12.sp, color = StatusPaid)
                                Text("-${Formatters.formatCurrency(invoice.discountTotal, invoice.currency)}", fontSize = 12.sp, color = StatusPaid)
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Total Amount", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                Formatters.formatCurrency(invoice.totalAmount, invoice.currency),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Amount Paid", fontSize = 12.sp, color = StatusPaid)
                            Text(Formatters.formatCurrency(invoice.amountPaid, invoice.currency), fontSize = 12.sp, color = StatusPaid)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Balance Due", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                Formatters.formatCurrency(invoice.balanceDue, invoice.currency),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = if (invoice.balanceDue > 0) MaterialTheme.colorScheme.error else StatusPaid
                            )
                        }
                    }

                    if (invoice.notes.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Notes: ${invoice.notes}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val sepaPayload = remember(invoice.id, invoice.balanceDue, invoice.currency, businessProfile.normalizedIban, businessProfile.normalizedBic, businessProfile.billingOwnerName) {
                SepaQrCodeGenerator.buildEpcPayload(invoice, businessProfile)
            }
            val sepaMatrix = remember(sepaPayload) {
                sepaPayload?.let { runCatching { SepaQrCodeGenerator.encodeQrMatrix(it, marginModules = 1) }.getOrNull() }
            }

            if (invoice.invoiceStatus != InvoiceStatus.QUOTE &&
                invoice.invoiceStatus != InvoiceStatus.DRAFT &&
                invoice.invoiceStatus != InvoiceStatus.CREDIT_NOTE &&
                sepaPayload != null &&
                sepaMatrix != null
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, OceanBlue.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .testTag("invoice_sepa_qr_card"),
                    colors = CardDefaults.cardColors(
                        containerColor = OceanBlue.copy(alpha = 0.06f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(8.dp),
                            shadowElevation = 1.dp,
                            modifier = Modifier.size(124.dp)
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .size(124.dp)
                                    .padding(6.dp)
                                    .testTag("invoice_sepa_qr_canvas")
                            ) {
                                val modulesW = sepaMatrix.width
                                val modulesH = sepaMatrix.height
                                val cellW = size.width / modulesW.toFloat()
                                val cellH = size.height / modulesH.toFloat()
                                for (y in 0 until modulesH) {
                                    for (x in 0 until modulesW) {
                                        if (sepaMatrix.get(x, y)) {
                                            drawRect(
                                                color = Color.Black,
                                                topLeft = Offset(x * cellW, y * cellH),
                                                size = Size(cellW + 0.5f, cellH + 0.5f)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.QrCode2,
                                    contentDescription = stringResource(R.string.sepa_qr_title),
                                    tint = OceanBlue,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.sepa_qr_title),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = OceanBlue
                                )
                            }
                            Text(
                                text = stringResource(R.string.sepa_qr_subtitle),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = businessProfile.billingOwnerName,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = businessProfile.normalizedIban,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${Formatters.formatCurrency(invoice.balanceDue, invoice.currency)} • Ref: ${invoice.id}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Action Buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (invoice.invoiceStatus == InvoiceStatus.QUOTE && onConvertQuoteToInvoice != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = OceanBlue.copy(alpha = 0.08f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.quote_convert_hint),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Button(
                                onClick = { onConvertQuoteToInvoice(invoice) },
                                colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("detail_convert_quote_btn")
                            ) {
                                Icon(Icons.Default.Transform, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_convert_to_invoice),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                } else if (invoice.invoiceStatus != InvoiceStatus.QUOTE &&
                    invoice.invoiceStatus != InvoiceStatus.DRAFT &&
                    invoice.invoiceStatus != InvoiceStatus.CREDIT_NOTE &&
                    invoice.balanceDue > 0.0
                ) {
                    if (onPayWithStripe != null) {
                        Button(
                            onClick = { onPayWithStripe(invoice) },
                            colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_pay_invoice_stripe")
                        ) {
                            Icon(Icons.Default.CreditCard, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Pay ${Formatters.formatCurrency(invoice.balanceDue, invoice.currency)} via Stripe (${stripePublishableState.modeLabel})",
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showPaymentDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = StatusPaid),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("record_payment_btn")
                        ) {
                            Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_record_payment))
                        }

                        OutlinedButton(
                            onClick = { onMarkAsPaid(invoice) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mark_paid_btn")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_mark_fully_paid))
                        }
                    }
                }

                // Duplicate & Issue Credit Note actions
                if (onDuplicateInvoice != null || (onCreateCreditNote != null &&
                        (invoice.invoiceStatus == InvoiceStatus.PAID ||
                            invoice.invoiceStatus == InvoiceStatus.PENDING ||
                            invoice.invoiceStatus == InvoiceStatus.OVERDUE))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onDuplicateInvoice != null) {
                            OutlinedButton(
                                onClick = { onDuplicateInvoice(invoice) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("duplicate_invoice_btn")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_duplicate_invoice), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (onCreateCreditNote != null &&
                            (invoice.invoiceStatus == InvoiceStatus.PAID ||
                                invoice.invoiceStatus == InvoiceStatus.PENDING ||
                                invoice.invoiceStatus == InvoiceStatus.OVERDUE)
                        ) {
                            OutlinedButton(
                                onClick = { showCreditNoteConfirm = true },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF6D28D9)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("issue_credit_note_btn")
                            ) {
                                Icon(Icons.Default.AssignmentReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.action_issue_credit_note), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            shareInvoiceSummary(context, invoice, businessProfile)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_invoice_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_share_receipt), fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusOverdue),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("delete_invoice_btn")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_delete), fontSize = 12.sp)
                    }
                }

                // AI Client Communication / Reminder Action
                OutlinedButton(
                    onClick = { showAiCommDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("invoice_detail_ai_comm_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = OceanBlue
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_ai_comm),
                        fontWeight = FontWeight.SemiBold,
                        color = OceanBlue
                    )
                }

                // Primary Export PDF & CSV actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showExportPdfDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_export_pdf_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = Color.White
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Export PDF",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            InvoiceCsvExporter.exportAndShareCsv(
                                context = context,
                                invoices = listOf(invoice),
                                fileNamePrefix = "Invoice_${invoice.id}",
                                businessProfile = businessProfile
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_export_csv_btn"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Receipt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = OceanBlue
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Export CSV",
                            fontWeight = FontWeight.Bold,
                            color = OceanBlue
                        )
                    }
                }
            }
        }
    }

    if (showExportPdfDialog) {
        ExportPdfDialog(
            invoice = invoice,
            onDismissRequest = { showExportPdfDialog = false },
            businessProfile = businessProfile
        )
    }

    if (showPaymentDialog) {
        RecordPaymentDialog(
            invoice = invoice,
            onDismiss = { showPaymentDialog = false },
            onConfirm = { amount, method, ref, notes ->
                showPaymentDialog = false
                onRecordPayment(invoice, amount, method, ref, notes)
            }
        )
    }

    if (showCreditNoteConfirm && onCreateCreditNote != null) {
        AlertDialog(
            onDismissRequest = { showCreditNoteConfirm = false },
            title = { Text(stringResource(R.string.credit_note_confirm_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(
                        R.string.credit_note_confirm_body,
                        invoice.id,
                        Formatters.formatCurrency(invoice.totalAmount, invoice.currency)
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreditNoteConfirm = false
                        onCreateCreditNote(invoice)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                    modifier = Modifier.testTag("confirm_credit_note_btn")
                ) {
                    Text(stringResource(R.string.credit_note_confirm_action), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreditNoteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_invoice_title)) },
            text = { Text(stringResource(R.string.delete_invoice_body, invoice.id)) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(invoice)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusOverdue)
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (showAiCommDialog) {
        val initialTone = if (invoice.balanceDue > 0 && invoice.invoiceStatus == InvoiceStatus.OVERDUE) {
            InvoiceCommunicationTone.OVERDUE_NOTICE
        } else if (invoice.balanceDue > 0) {
            InvoiceCommunicationTone.PAYMENT_REMINDER
        } else {
            InvoiceCommunicationTone.FRIENDLY_WELCOME
        }

        AiCommunicationGeneratorDialog(
            clientName = invoice.clientName,
            invoiceId = invoice.id,
            amount = if (invoice.balanceDue > 0) invoice.balanceDue else invoice.totalAmount,
            currency = invoice.currency,
            dueDate = Formatters.formatDate(invoice.dueDate),
            initialTone = initialTone,
            onDismiss = { showAiCommDialog = false }
        )
    }
}

private fun shareInvoiceSummary(
    context: Context,
    invoice: InvoiceEntity,
    businessProfile: BusinessProfile = BusinessProfile()
) {
    val itemsSummary = invoice.items.joinToString("\n") {
        "- ${it.description} (${it.quantity} x ${Formatters.formatCurrency(it.unitPrice, invoice.currency)}) = ${Formatters.formatCurrency(it.totalAmount, invoice.currency)}"
    }

    val text = """
        === OISTARS BILLING INVOICE ===
        Invoice #: ${invoice.id}
        Client: ${invoice.clientName}
        Issue Date: ${Formatters.formatDate(invoice.issueDate)}
        Due Date: ${Formatters.formatDate(invoice.dueDate)}
        Status: ${invoice.status}
        
        Items:
        $itemsSummary
        
        Subtotal: ${Formatters.formatCurrency(invoice.subtotal, invoice.currency)}
        VAT/Tax: ${Formatters.formatCurrency(invoice.taxTotal, invoice.currency)}
        Total: ${Formatters.formatCurrency(invoice.totalAmount, invoice.currency)}
        Amount Paid: ${Formatters.formatCurrency(invoice.amountPaid, invoice.currency)}
        Balance Due: ${Formatters.formatCurrency(invoice.balanceDue, invoice.currency)}
        
        Payment Details:
        ${businessProfile.legalName} (${businessProfile.businessAddress})
        Beneficiary: ${businessProfile.billingOwnerName}
        Bank: ${businessProfile.bankName}
        IBAN: ${businessProfile.normalizedIban}
        BIC: ${businessProfile.normalizedBic}
    """.trimIndent()

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_TEXT, text)
        type = "text/plain"
    }
    context.startActivity(Intent.createChooser(sendIntent, "Share Invoice ${invoice.id}"))
}
