package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ClientEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.model.BusinessProfile
import com.example.data.model.InvoiceItem
import com.example.data.model.InvoiceStatus
import com.example.data.service.StripePublishableConfigState
import com.example.ui.components.ExpensesLedgerSection
import com.example.ui.components.InvoiceListItemCard
import com.example.ui.components.SearchBar
import com.example.ui.components.VatSummaryDialog
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.util.InvoiceCsvExporter
import com.oistars.billings.R

@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
fun InvoicesScreen(
    invoices: List<InvoiceEntity>,
    clients: List<ClientEntity>,
    selectedFilter: String,
    searchQuery: String,
    onFilterChange: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onMarkAsPaid: (InvoiceEntity) -> Unit,
    onRecordPayment: (InvoiceEntity, Double, String, String, String) -> Unit,
    onDeleteInvoice: (InvoiceEntity) -> Unit,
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
    expenses: List<ExpenseEntity> = emptyList(),
    onSaveExpense: (ExpenseEntity) -> Unit = {},
    onDeleteExpense: (ExpenseEntity) -> Unit = {},
    stripePublishableState: StripePublishableConfigState = StripePublishableConfigState(),
    onPayWithStripe: ((InvoiceEntity) -> Unit)? = null,
    businessProfile: BusinessProfile = BusinessProfile(),
    onSendOverdueReminder: (() -> Unit)? = null,
    onConvertQuoteToInvoice: ((InvoiceEntity) -> Unit)? = null,
    onDuplicateInvoice: ((InvoiceEntity) -> Unit)? = null,
    onCreateCreditNote: ((InvoiceEntity) -> Unit)? = null
) {
    val context = LocalContext.current
    var activeSection by remember { mutableIntStateOf(0) } // 0 = Invoices & Quotes, 1 = Expenses
    var showCreateSheet by remember { mutableStateOf(false) }
    var showVatDialog by remember { mutableStateOf(false) }
    var selectedInvoiceForDetail by remember { mutableStateOf<InvoiceEntity?>(null) }

    val filterOptions = listOf(
        "ALL" to stringResource(R.string.invoices_filter_all, invoices.size),
        "PENDING" to stringResource(R.string.invoices_filter_pending, invoices.count { it.invoiceStatus == InvoiceStatus.PENDING }),
        "PAID" to stringResource(R.string.invoices_filter_paid, invoices.count { it.invoiceStatus == InvoiceStatus.PAID }),
        "OVERDUE" to stringResource(R.string.invoices_filter_overdue, invoices.count { it.invoiceStatus == InvoiceStatus.OVERDUE }),
        "QUOTE" to stringResource(R.string.invoices_filter_quotes, invoices.count { it.invoiceStatus == InvoiceStatus.QUOTE }),
        "CREDIT_NOTE" to stringResource(R.string.invoices_filter_credits, invoices.count { it.invoiceStatus == InvoiceStatus.CREDIT_NOTE }),
        "DRAFT" to stringResource(R.string.invoices_filter_draft, invoices.count { it.invoiceStatus == InvoiceStatus.DRAFT })
    )

    val filteredInvoices = invoices.filter { invoice ->
        val matchesFilter = when (selectedFilter) {
            "ALL" -> true
            "PENDING" -> invoice.invoiceStatus == InvoiceStatus.PENDING
            "PAID" -> invoice.invoiceStatus == InvoiceStatus.PAID
            "OVERDUE" -> invoice.invoiceStatus == InvoiceStatus.OVERDUE
            "QUOTE" -> invoice.invoiceStatus == InvoiceStatus.QUOTE
            "CREDIT_NOTE" -> invoice.invoiceStatus == InvoiceStatus.CREDIT_NOTE
            "DRAFT" -> invoice.invoiceStatus == InvoiceStatus.DRAFT
            else -> true
        }

        val matchesSearch = if (searchQuery.isBlank()) true else {
            invoice.id.contains(searchQuery, ignoreCase = true) ||
                invoice.clientName.contains(searchQuery, ignoreCase = true) ||
                invoice.notes.contains(searchQuery, ignoreCase = true) ||
                invoice.items.any { it.description.contains(searchQuery, ignoreCase = true) }
        }

        matchesFilter && matchesSearch
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Compact segmented toggle: keeps bottom navigation compact with zero extra tabs
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("invoices_section_toggle")
        ) {
            SegmentedButton(
                selected = activeSection == 0,
                onClick = { activeSection = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("tab_invoices_documents")
            ) {
                Text(stringResource(R.string.invoices_tab_documents), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
            }
            SegmentedButton(
                selected = activeSection == 1,
                onClick = { activeSection = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("tab_invoices_expenses")
            ) {
                Text("${stringResource(R.string.invoices_tab_expenses)} (${expenses.size})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
            }
        }

        // Shared search + VAT + CSV row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                SearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchChange,
                    placeholder = stringResource(R.string.invoices_search_placeholder)
                )
            }
            OutlinedButton(
                onClick = { showVatDialog = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("invoices_vat_summary_btn")
            ) {
                Text(stringResource(R.string.action_vat_short), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            if (activeSection == 0) {
                OutlinedButton(
                    onClick = {
                        InvoiceCsvExporter.exportAndShareCsv(
                            context = context,
                            invoices = filteredInvoices,
                            fileNamePrefix = "Oistars_Invoices_${selectedFilter}",
                            businessProfile = businessProfile
                        )
                    },
                    enabled = filteredInvoices.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("invoices_export_csv_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = stringResource(R.string.action_export_csv),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("CSV", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                if (onSendOverdueReminder != null && invoices.any { it.invoiceStatus == InvoiceStatus.OVERDUE && it.balanceDue > 0.0 }) {
                    IconButton(
                        onClick = onSendOverdueReminder,
                        modifier = Modifier.testTag("invoices_notify_overdue_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = stringResource(R.string.overdue_reminder_action),
                            tint = StatusOverdue
                        )
                    }
                }
            }
        }

        if (activeSection == 1) {
            ExpensesLedgerSection(
                expenses = expenses,
                currency = businessProfile.currency,
                defaultVatRate = businessProfile.defaultVatRate,
                searchQuery = searchQuery,
                businessProfile = businessProfile,
                onSaveExpense = onSaveExpense,
                onDeleteExpense = onDeleteExpense,
                modifier = Modifier.weight(1f)
            )
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    val selectedTabIndex = filterOptions.indexOfFirst { it.first == selectedFilter }.coerceAtLeast(0)
                    PrimaryScrollableTabRow(
                        selectedTabIndex = selectedTabIndex,
                        edgePadding = 16.dp,
                        divider = {}
                    ) {
                        filterOptions.forEachIndexed { index, (key, label) ->
                            Tab(
                                selected = selectedTabIndex == index,
                                onClick = { onFilterChange(key) },
                                text = {
                                    Text(
                                        text = label,
                                        fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 13.sp
                                    )
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (filteredInvoices.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                    contentDescription = null,
                                    modifier = Modifier.size(56.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                )
                                Text(
                                    text = if (searchQuery.isNotBlank()) {
                                        stringResource(R.string.invoices_empty_search, searchQuery)
                                    } else {
                                        stringResource(R.string.invoices_empty_view)
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = { showCreateSheet = true }) {
                                    Text(stringResource(R.string.invoices_create_prompt))
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredInvoices, key = { it.id }) { invoice ->
                                InvoiceListItemCard(
                                    invoice = invoice,
                                    onClick = { selectedInvoiceForDetail = invoice },
                                    onMarkAsPaid = { onMarkAsPaid(invoice) },
                                    onPayWithStripe = onPayWithStripe?.let { payHandler -> { payHandler(invoice) } },
                                    onConvertQuoteToInvoice = onConvertQuoteToInvoice?.let { handler -> { handler(invoice) } },
                                    businessProfile = businessProfile
                                )
                            }
                        }
                    }
                }

                FloatingActionButton(
                    onClick = { showCreateSheet = true },
                    containerColor = OceanBlue,
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(20.dp)
                        .testTag("create_invoice_fab")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Add, contentDescription = stringResource(R.string.action_new_invoice))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_new_invoice), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showCreateSheet) {
        CreateInvoiceSheet(
            clients = clients,
            onDismiss = { showCreateSheet = false },
            onSaveInvoice = { clientId, clientName, clientEmail, items, paymentTerms, notes, status, currency ->
                onSaveInvoice(clientId, clientName, clientEmail, items, paymentTerms, notes, status, currency)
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
            onPayWithStripe = onPayWithStripe?.let { payHandler ->
                { invoice ->
                    payHandler(invoice)
                    selectedInvoiceForDetail = null
                }
            },
            businessProfile = businessProfile,
            onConvertQuoteToInvoice = onConvertQuoteToInvoice?.let { handler ->
                { quote ->
                    handler(quote)
                    selectedInvoiceForDetail = null
                }
            },
            onDuplicateInvoice = onDuplicateInvoice?.let { handler ->
                { source ->
                    handler(source)
                    selectedInvoiceForDetail = null
                }
            },
            onCreateCreditNote = onCreateCreditNote?.let { handler ->
                { source ->
                    handler(source)
                    selectedInvoiceForDetail = null
                }
            }
        )
    }

    if (showVatDialog) {
        VatSummaryDialog(
            invoices = invoices,
            expenses = expenses,
            businessProfile = businessProfile,
            onDismissRequest = { showVatDialog = false }
        )
    }
}
