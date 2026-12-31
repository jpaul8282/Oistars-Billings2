package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Savings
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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ExpenseEntity
import com.example.data.model.BusinessProfile
import com.example.data.model.ExpenseCategory
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.util.ExpenseReceiptStorage
import com.example.util.ExpensesCsvExporter
import com.oistars.billings.R
import java.util.Locale
import kotlin.math.round

@Composable
private fun expenseCategoryLabel(category: ExpenseCategory): String = when (category) {
    ExpenseCategory.SOFTWARE -> stringResource(R.string.expenses_cat_software)
    ExpenseCategory.HOSTING -> stringResource(R.string.expenses_cat_hosting)
    ExpenseCategory.OFFICE -> stringResource(R.string.expenses_cat_office)
    ExpenseCategory.TRAVEL -> stringResource(R.string.expenses_cat_travel)
    ExpenseCategory.MARKETING -> stringResource(R.string.expenses_cat_marketing)
    ExpenseCategory.PROFESSIONAL -> stringResource(R.string.expenses_cat_professional)
    ExpenseCategory.INVENTORY -> stringResource(R.string.expenses_cat_inventory)
    ExpenseCategory.OTHER -> stringResource(R.string.expenses_cat_other)
}

@Composable
fun ExpensesLedgerSection(
    expenses: List<ExpenseEntity>,
    currency: String = "EUR",
    defaultVatRate: Double = 21.0,
    searchQuery: String = "",
    businessProfile: BusinessProfile = BusinessProfile(),
    onSaveExpense: (ExpenseEntity) -> Unit,
    onDeleteExpense: (ExpenseEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf<String>("ALL") }
    var showFormDialog by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var deletingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }

    val filteredExpenses = remember(expenses, selectedCategory, searchQuery) {
        expenses.filter { exp ->
            val matchesCategory = selectedCategory == "ALL" || exp.category.equals(selectedCategory, ignoreCase = true)
            val matchesQuery = searchQuery.isBlank() ||
                exp.vendorName.contains(searchQuery, ignoreCase = true) ||
                exp.description.contains(searchQuery, ignoreCase = true) ||
                exp.receiptRef.contains(searchQuery, ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }

    val totalGross = remember(filteredExpenses) { filteredExpenses.sumOf { it.grossAmount } }
    val totalInputVat = remember(filteredExpenses) { filteredExpenses.sumOf { it.vatAmount } }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // KPI Summary Cards
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricStatCard(
                    title = stringResource(R.string.expenses_total_gross),
                    amount = totalGross,
                    currency = currency,
                    icon = Icons.Default.Receipt,
                    iconColor = StatusOverdue,
                    subtitle = stringResource(R.string.expenses_records_count, filteredExpenses.size),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("expenses_total_gross_card")
                )
                MetricStatCard(
                    title = stringResource(R.string.expenses_input_vat),
                    amount = totalInputVat,
                    currency = currency,
                    icon = Icons.Default.Savings,
                    iconColor = StatusPaid,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("expenses_input_vat_card")
                )
            }

            // Category Filter Chips & CSV Export
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == "ALL",
                        onClick = { selectedCategory = "ALL" },
                        label = { Text(stringResource(R.string.expenses_filter_all), fontSize = 12.sp) },
                        modifier = Modifier.testTag("expense_filter_all")
                    )
                    ExpenseCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat.name,
                            onClick = { selectedCategory = cat.name },
                            label = { Text(expenseCategoryLabel(cat), fontSize = 12.sp) },
                            modifier = Modifier.testTag("expense_filter_${cat.name.lowercase()}")
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        ExpensesCsvExporter.exportAndShareCsv(context, filteredExpenses, businessProfile)
                    },
                    enabled = filteredExpenses.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("expenses_export_csv_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = stringResource(R.string.expenses_export_csv),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_export_csv), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            if (filteredExpenses.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 24.dp),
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
                            text = stringResource(R.string.expenses_empty_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.expenses_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = {
                            editingExpense = null
                            showFormDialog = true
                        }) {
                            Text(stringResource(R.string.expenses_add_button))
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredExpenses, key = { it.id }) { expense ->
                        ExpenseListCard(
                            expense = expense,
                            onEdit = {
                                editingExpense = expense
                                showFormDialog = true
                            },
                            onDelete = { deletingExpense = expense }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingExpense = null
                showFormDialog = true
            },
            containerColor = OceanBlue,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_expense_fab")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.expenses_add_button))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.expenses_add_button), fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showFormDialog) {
        ExpenseFormDialog(
            existing = editingExpense,
            currency = currency,
            defaultVatRate = defaultVatRate,
            onDismiss = { showFormDialog = false },
            onSave = { saved ->
                onSaveExpense(saved)
                showFormDialog = false
            }
        )
    }

    deletingExpense?.let { exp ->
        AlertDialog(
            onDismissRequest = { deletingExpense = null },
            title = { Text(stringResource(R.string.expenses_delete_title), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    stringResource(
                        R.string.expenses_delete_confirm,
                        exp.vendorName,
                        Formatters.formatCurrency(exp.grossAmount, exp.currency)
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        ExpenseReceiptStorage.deleteReceipt(exp.receiptImagePath)
                        onDeleteExpense(exp)
                        deletingExpense = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusOverdue)
                ) {
                    Text(stringResource(R.string.action_delete), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingExpense = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ExpenseListCard(
    expense: ExpenseEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val categoryEnum = ExpenseCategory.fromString(expense.category)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit() }
            .testTag("expense_card_${expense.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = OceanBlue.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = expenseCategoryLabel(categoryEnum),
                            color = OceanBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = Formatters.formatShortDate(expense.expenseDate),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = Formatters.formatCurrency(expense.grossAmount, expense.currency),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = expense.vendorName,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (expense.description.isNotBlank()) {
                Text(
                    text = expense.description,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = stringResource(
                            R.string.expenses_preview_summary,
                            Formatters.formatCurrency(expense.vatAmount, expense.currency),
                            Formatters.formatCurrency(expense.grossAmount, expense.currency)
                        ) + " (${expense.vatRate.toInt()}%)",
                        fontSize = 11.sp,
                        color = StatusPaid,
                        fontWeight = FontWeight.Medium
                    )
                    if (expense.receiptRef.isNotBlank()) {
                        Text(
                            text = "Ref: ${expense.receiptRef}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (expense.receiptImagePath.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = OceanBlue.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Image,
                                    contentDescription = stringResource(R.string.receipt_attached_badge),
                                    tint = OceanBlue,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = stringResource(R.string.receipt_attached_badge),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = OceanBlue
                                )
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("expense_edit_${expense.id}")) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.expenses_edit_title),
                            tint = OceanBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("expense_delete_${expense.id}")) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = StatusOverdue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseFormDialog(
    existing: ExpenseEntity?,
    currency: String,
    defaultVatRate: Double,
    onDismiss: () -> Unit,
    onSave: (ExpenseEntity) -> Unit
) {
    val context = LocalContext.current
    var vendor by remember { mutableStateOf(existing?.vendorName ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var selectedCategory by remember { mutableStateOf(ExpenseCategory.fromString(existing?.category ?: ExpenseCategory.SOFTWARE.name)) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var netAmountText by remember { mutableStateOf(existing?.let { String.format(Locale.US, "%.2f", it.netAmount) } ?: "") }
    var vatRateText by remember { mutableStateOf((existing?.vatRate ?: defaultVatRate).toInt().toString()) }
    var receiptRef by remember { mutableStateOf(existing?.receiptRef ?: "") }
    var receiptImagePath by remember { mutableStateOf(existing?.receiptImagePath ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    val receiptBitmap = remember(receiptImagePath) { ExpenseReceiptStorage.loadReceiptBitmap(receiptImagePath) }

    val receiptPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            ExpenseReceiptStorage.saveReceiptFromUri(context, uri, existing?.id ?: vendor.ifBlank { "exp" })
                .onSuccess { newPath ->
                    if (receiptImagePath.isNotBlank() && receiptImagePath != newPath) {
                        ExpenseReceiptStorage.deleteReceipt(receiptImagePath)
                    }
                    receiptImagePath = newPath
                    Toast.makeText(context, context.getString(R.string.receipt_saved_toast), Toast.LENGTH_SHORT).show()
                }
                .onFailure { err ->
                    Toast.makeText(
                        context,
                        context.getString(R.string.receipt_save_error, err.localizedMessage ?: "error"),
                        Toast.LENGTH_LONG
                    ).show()
                }
        }
    }

    val netValue = (netAmountText.replace(',', '.').toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val vatRateValue = (vatRateText.replace(',', '.').toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)
    val computedVat = round(netValue * vatRateValue) / 100.0
    val computedGross = netValue + computedVat

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existing == null) stringResource(R.string.expenses_new_title) else stringResource(R.string.expenses_edit_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = vendor,
                    onValueChange = { vendor = it },
                    label = { Text(stringResource(R.string.expenses_vendor_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_vendor_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.expenses_description_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = !categoryExpanded }
                ) {
                    OutlinedTextField(
                        value = expenseCategoryLabel(selectedCategory),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.expenses_category_label)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false }
                    ) {
                        ExpenseCategory.entries.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(expenseCategoryLabel(cat)) },
                                onClick = {
                                    selectedCategory = cat
                                    categoryExpanded = false
                                }
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = netAmountText,
                        onValueChange = { netAmountText = it },
                        label = { Text(stringResource(R.string.expenses_net_amount_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("expense_net_input")
                    )
                    OutlinedTextField(
                        value = vatRateText,
                        onValueChange = { vatRateText = it },
                        label = { Text(stringResource(R.string.expenses_vat_rate_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }

                // Quick Dutch VAT rate chips (21% / 9% / 0%)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(21, 9, 0).forEach { rate ->
                        FilterChip(
                            selected = vatRateValue.toInt() == rate,
                            onClick = { vatRateText = rate.toString() },
                            label = { Text("$rate%", fontSize = 12.sp) }
                        )
                    }
                }

                Surface(
                    color = StatusPaid.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(
                            R.string.expenses_preview_summary,
                            Formatters.formatCurrency(computedVat, currency),
                            Formatters.formatCurrency(computedGross, currency)
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = StatusPaid,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                OutlinedTextField(
                    value = receiptRef,
                    onValueChange = { receiptRef = it },
                    label = { Text(stringResource(R.string.expenses_receipt_ref_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Zero-permission Photo Picker receipt attachment
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.receipt_photo_label),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (receiptBitmap != null) {
                        Image(
                            bitmap = receiptBitmap.asImageBitmap(),
                            contentDescription = stringResource(R.string.receipt_preview_cd),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                receiptPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("expense_attach_receipt_btn")
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (receiptImagePath.isBlank()) {
                                    stringResource(R.string.receipt_attach_btn)
                                } else {
                                    stringResource(R.string.receipt_replace_btn)
                                },
                                fontSize = 12.sp
                            )
                        }
                        if (receiptImagePath.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    ExpenseReceiptStorage.deleteReceipt(receiptImagePath)
                                    receiptImagePath = ""
                                },
                                modifier = Modifier.testTag("expense_remove_receipt_btn")
                            ) {
                                Text(stringResource(R.string.receipt_remove_btn), color = StatusOverdue, fontSize = 12.sp)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(stringResource(R.string.expenses_notes_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val now = System.currentTimeMillis()
                    val expense = ExpenseEntity(
                        id = existing?.id ?: "EXP-${(now % 100000).toString().padStart(5, '0')}",
                        vendorName = vendor.trim(),
                        category = selectedCategory.name,
                        description = description.trim(),
                        netAmount = netValue,
                        vatRate = vatRateValue,
                        vatAmount = computedVat,
                        grossAmount = computedGross,
                        currency = existing?.currency ?: currency,
                        expenseDate = existing?.expenseDate ?: now,
                        receiptRef = receiptRef.trim(),
                        receiptImagePath = receiptImagePath,
                        notes = notes.trim(),
                        createdAt = existing?.createdAt ?: now
                    )
                    onSave(expense)
                },
                enabled = vendor.isNotBlank() && netValue > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                modifier = Modifier.testTag("expense_save_btn")
            ) {
                Text(stringResource(R.string.expenses_save), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
