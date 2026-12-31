package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oistars.billings.R
import com.example.data.local.ClientEntity
import com.example.data.local.LineItemTemplate
import com.example.data.local.LineItemTemplateStore
import com.example.data.model.InvoiceItem
import com.example.data.model.InvoiceStatus
import com.example.data.service.InvoiceCommunicationTone
import com.example.ui.components.AiCommunicationGeneratorDialog
import com.example.ui.components.Formatters
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusPaid

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateInvoiceSheet(
    clients: List<ClientEntity>,
    preselectedClient: ClientEntity? = null,
    onDismiss: () -> Unit,
    onSaveInvoice: (
        clientId: String,
        clientName: String,
        clientEmail: String,
        items: List<InvoiceItem>,
        paymentTerms: String,
        notes: String,
        status: String,
        currency: String
    ) -> Unit
) {
    val context = LocalContext.current
    val bottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val templateStore = remember { LineItemTemplateStore(context) }
    var templates by remember { mutableStateOf(templateStore.loadAll()) }

    var selectedClientId by remember { mutableStateOf(preselectedClient?.id ?: clients.firstOrNull()?.id ?: "") }
    var customClientName by remember { mutableStateOf(preselectedClient?.name ?: "") }
    var customClientEmail by remember { mutableStateOf(preselectedClient?.email ?: "") }
    var isNewClientMode by remember { mutableStateOf(clients.isEmpty()) }
    var clientDropdownExpanded by remember { mutableStateOf(false) }

    var selectedCurrency by remember { mutableStateOf("EUR") }
    var paymentTerms by remember { mutableStateOf(context.getString(R.string.create_inv_term_net14)) }
    var termsDropdownExpanded by remember { mutableStateOf(false) }
    var notesText by remember { mutableStateOf(context.getString(R.string.create_inv_default_note)) }
    var showAiGeneratorDialog by remember { mutableStateOf(false) }

    // Line items list
    val lineItems = remember {
        mutableStateListOf(
            InvoiceItem(
                description = "Monthly E-Commerce Platform Retainer",
                quantity = 1.0,
                unitPrice = 750.00,
                taxRate = 21.0,
                discountPercent = 0.0
            )
        )
    }

    val selectedClient = clients.firstOrNull { it.id == selectedClientId }

    val subtotal = lineItems.sumOf { it.subtotal }
    val discountTotal = lineItems.sumOf { it.discountAmount }
    val taxTotal = lineItems.sumOf { it.taxAmount }
    val grandTotal = lineItems.sumOf { it.totalAmount }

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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.create_inv_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.create_inv_close))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Client Selection
            Text(
                text = stringResource(R.string.create_inv_client_details),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (!isNewClientMode && clients.isNotEmpty()) {
                ExposedDropdownMenuBox(
                    expanded = clientDropdownExpanded,
                    onExpandedChange = { clientDropdownExpanded = !clientDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedClient?.name ?: stringResource(R.string.create_inv_select_client),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.create_inv_select_client)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = clientDropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = clientDropdownExpanded,
                        onDismissRequest = { clientDropdownExpanded = false }
                    ) {
                        clients.forEach { client ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(client.name, fontWeight = FontWeight.SemiBold)
                                        if (client.email.isNotBlank()) {
                                            Text(client.email, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                },
                                onClick = {
                                    selectedClientId = client.id
                                    clientDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                TextButton(
                    onClick = { isNewClientMode = true },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.create_inv_enter_new_store))
                }
            } else {
                OutlinedTextField(
                    value = customClientName,
                    onValueChange = { customClientName = it },
                    label = { Text(stringResource(R.string.create_inv_store_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("client_name_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = customClientEmail,
                    onValueChange = { customClientEmail = it },
                    label = { Text(stringResource(R.string.create_inv_client_email)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (clients.isNotEmpty()) {
                    TextButton(
                        onClick = { isNewClientMode = false },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(stringResource(R.string.create_inv_select_existing))
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Payment Terms & Currency
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val termsList = listOf(
                    stringResource(R.string.create_inv_term_net7),
                    stringResource(R.string.create_inv_term_net14),
                    stringResource(R.string.create_inv_term_net30),
                    stringResource(R.string.create_inv_term_due)
                )
                ExposedDropdownMenuBox(
                    expanded = termsDropdownExpanded,
                    onExpandedChange = { termsDropdownExpanded = !termsDropdownExpanded },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = paymentTerms,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.create_inv_terms)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = termsDropdownExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = termsDropdownExpanded,
                        onDismissRequest = { termsDropdownExpanded = false }
                    ) {
                        termsList.forEach { term ->
                            DropdownMenuItem(
                                text = { Text(term) },
                                onClick = {
                                    paymentTerms = term
                                    termsDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = selectedCurrency,
                    onValueChange = { selectedCurrency = it.uppercase() },
                    label = { Text(stringResource(R.string.create_inv_currency)) },
                    singleLine = true,
                    modifier = Modifier.weight(0.6f)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Line Items Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.create_inv_line_items),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )

                TextButton(
                    onClick = {
                        lineItems.add(
                            InvoiceItem(
                                description = "",
                                quantity = 1.0,
                                unitPrice = 0.0,
                                taxRate = 21.0,
                                discountPercent = 0.0
                            )
                        )
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.create_inv_add_item))
                }
            }

            // Reusable Line-Item Templates
            if (templates.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.tpl_section_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    templates.forEach { tpl ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                lineItems.add(
                                    InvoiceItem(
                                        description = tpl.description,
                                        quantity = tpl.defaultQuantity,
                                        unitPrice = tpl.unitPrice,
                                        taxRate = tpl.taxRate,
                                        discountPercent = tpl.discountPercent
                                    )
                                )
                            },
                            label = {
                                Text(
                                    text = "${tpl.description} (${Formatters.formatCurrency(tpl.unitPrice, selectedCurrency)})",
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("invoice_template_chip_${tpl.id}")
                        )
                    }
                }
            }

            // Line Items List
            lineItems.forEachIndexed { index, item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.create_inv_item_num, index + 1),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (item.description.isNotBlank() && item.unitPrice > 0.0) {
                                    TextButton(
                                        onClick = {
                                            templates = templateStore.saveTemplate(
                                                LineItemTemplate(
                                                    description = item.description,
                                                    defaultQuantity = item.quantity,
                                                    unitPrice = item.unitPrice,
                                                    taxRate = item.taxRate,
                                                    discountPercent = item.discountPercent
                                                )
                                            )
                                            Toast.makeText(context, context.getString(R.string.tpl_saved_toast), Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("save_template_item_$index")
                                    ) {
                                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(14.dp), tint = OceanBlue)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.tpl_save_item), fontSize = 11.sp, color = OceanBlue)
                                    }
                                }
                                if (lineItems.size > 1) {
                                    IconButton(
                                        onClick = { lineItems.removeAt(index) }
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.create_inv_remove_item),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        OutlinedTextField(
                            value = item.description,
                            onValueChange = { newDesc ->
                                lineItems[index] = item.copy(description = newDesc)
                            },
                            label = { Text(stringResource(R.string.create_inv_description)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            var qtyStr by remember(item.id) { mutableStateOf(if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()) }
                            var priceStr by remember(item.id) { mutableStateOf(if (item.unitPrice > 0) item.unitPrice.toString() else "") }
                            var taxStr by remember(item.id) { mutableStateOf(item.taxRate.toInt().toString()) }
                            var discStr by remember(item.id) { mutableStateOf(if (item.discountPercent > 0.0) item.discountPercent.toInt().toString() else "0") }

                            OutlinedTextField(
                                value = qtyStr,
                                onValueChange = {
                                    qtyStr = it
                                    val q = it.replace(',', '.').toDoubleOrNull() ?: 1.0
                                    lineItems[index] = item.copy(quantity = q)
                                },
                                label = { Text(stringResource(R.string.create_inv_qty)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(0.85f)
                            )

                            OutlinedTextField(
                                value = priceStr,
                                onValueChange = {
                                    priceStr = it
                                    val p = it.replace(',', '.').toDoubleOrNull() ?: 0.0
                                    lineItems[index] = item.copy(unitPrice = p)
                                },
                                label = { Text(stringResource(R.string.create_inv_price, selectedCurrency)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1.25f)
                            )

                            OutlinedTextField(
                                value = discStr,
                                onValueChange = {
                                    discStr = it
                                    val d = (it.replace(',', '.').toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)
                                    lineItems[index] = item.copy(discountPercent = d)
                                },
                                label = { Text(stringResource(R.string.inv_discount_label)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(0.85f)
                                    .testTag("line_item_discount_$index")
                            )

                            OutlinedTextField(
                                value = taxStr,
                                onValueChange = {
                                    taxStr = it
                                    val t = (it.replace(',', '.').toDoubleOrNull() ?: 21.0).coerceIn(0.0, 100.0)
                                    lineItems[index] = item.copy(taxRate = t)
                                },
                                label = { Text(stringResource(R.string.create_inv_vat)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(0.85f)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.create_inv_item_total, Formatters.formatCurrency(item.totalAmount, selectedCurrency)),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Notes & AI Communication Generator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.create_inv_notes_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    onClick = { showAiGeneratorDialog = true },
                    modifier = Modifier.testTag("open_ai_note_generator_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = OceanBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.create_inv_ai_generate),
                        color = OceanBlue,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
            }

            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it },
                placeholder = { Text(stringResource(R.string.create_inv_notes_placeholder)) },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Totals Summary Box
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.create_inv_subtotal), fontSize = 13.sp)
                        Text(Formatters.formatCurrency(subtotal, selectedCurrency), fontSize = 13.sp)
                    }
                    if (discountTotal > 0.0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.inv_discount_total), fontSize = 13.sp, color = StatusPaid)
                            Text("-${Formatters.formatCurrency(discountTotal, selectedCurrency)}", fontSize = 13.sp, color = StatusPaid)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.create_inv_vat_total), fontSize = 13.sp)
                        Text(Formatters.formatCurrency(taxTotal, selectedCurrency), fontSize = 13.sp)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.create_inv_total_amount), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            Formatters.formatCurrency(grandTotal, selectedCurrency),
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Create Buttons: Draft, Quote, and Issue Invoice
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val cName = if (isNewClientMode) customClientName.ifBlank { "New Client Store" } else selectedClient?.name ?: "Client Store"
                            val cEmail = if (isNewClientMode) customClientEmail else selectedClient?.email ?: ""
                            val cId = if (isNewClientMode) "CLI-${System.currentTimeMillis() % 10000}" else selectedClientId

                            onSaveInvoice(
                                cId,
                                cName,
                                cEmail,
                                lineItems.filter { it.description.isNotBlank() },
                                paymentTerms,
                                notesText,
                                InvoiceStatus.DRAFT.name,
                                selectedCurrency
                            )
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("create_draft_submit_btn")
                    ) {
                        Text(stringResource(R.string.action_save_draft), maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = {
                            val cName = if (isNewClientMode) customClientName.ifBlank { "New Client Store" } else selectedClient?.name ?: "Client Store"
                            val cEmail = if (isNewClientMode) customClientEmail else selectedClient?.email ?: ""
                            val cId = if (isNewClientMode) "CLI-${System.currentTimeMillis() % 10000}" else selectedClientId

                            val validItems = if (lineItems.none { it.description.isNotBlank() }) {
                                listOf(InvoiceItem(description = "E-Commerce Billing Proposal", quantity = 1.0, unitPrice = 500.0, taxRate = 21.0))
                            } else {
                                lineItems.filter { it.description.isNotBlank() }
                            }

                            onSaveInvoice(
                                cId,
                                cName,
                                cEmail,
                                validItems,
                                paymentTerms,
                                notesText,
                                InvoiceStatus.QUOTE.name,
                                selectedCurrency
                            )
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("create_quote_submit_btn")
                    ) {
                        Text(stringResource(R.string.action_save_quote), color = OceanBlue, maxLines = 1)
                    }
                }

                Button(
                    onClick = {
                        val cName = if (isNewClientMode) customClientName.ifBlank { "New Client Store" } else selectedClient?.name ?: "Client Store"
                        val cEmail = if (isNewClientMode) customClientEmail else selectedClient?.email ?: ""
                        val cId = if (isNewClientMode) "CLI-${System.currentTimeMillis() % 10000}" else selectedClientId

                        val validItems = if (lineItems.none { it.description.isNotBlank() }) {
                            listOf(InvoiceItem(description = "E-Commerce Billing Services", quantity = 1.0, unitPrice = 500.0, taxRate = 21.0))
                        } else {
                            lineItems.filter { it.description.isNotBlank() }
                        }

                        onSaveInvoice(
                            cId,
                            cName,
                            cEmail,
                            validItems,
                            paymentTerms,
                            notesText,
                            InvoiceStatus.PENDING.name,
                            selectedCurrency
                        )
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("create_invoice_submit_btn")
                ) {
                    Text(stringResource(R.string.action_issue_invoice), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showAiGeneratorDialog) {
        val cName = if (isNewClientMode) customClientName.ifBlank { "Client Store" } else selectedClient?.name ?: "Client Store"
        AiCommunicationGeneratorDialog(
            clientName = cName,
            invoiceId = "INV-NEW",
            amount = grandTotal,
            currency = selectedCurrency,
            dueDate = paymentTerms,
            initialTone = InvoiceCommunicationTone.FRIENDLY_WELCOME,
            onDismiss = { showAiGeneratorDialog = false },
            onApplyToInvoiceNotes = { generatedNote ->
                notesText = generatedNote
            }
        )
    }
}
