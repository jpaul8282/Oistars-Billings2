package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.model.BusinessProfile
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.util.AnnualPnlExporter
import com.oistars.billings.R
import java.util.Locale
import kotlin.math.abs

@Composable
fun AnnualPnlSummaryDialog(
    invoices: List<InvoiceEntity>,
    expenses: List<ExpenseEntity>,
    businessProfile: BusinessProfile = BusinessProfile(),
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current
    var selectedYear by remember { mutableIntStateOf(AnnualPnlExporter.currentYear()) }
    val summary = remember(invoices, expenses, selectedYear) {
        AnnualPnlExporter.computeAnnualSummary(invoices, expenses, selectedYear)
    }
    val cur = businessProfile.currency

    AlertDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .padding(16.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .testTag("annual_pnl_dialog"),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = Icons.Default.Analytics,
                    contentDescription = null,
                    tint = OceanBlue,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.annual_pnl_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${businessProfile.legalName} • $selectedYear",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { selectedYear -= 1 },
                        modifier = Modifier.testTag("pnl_year_prev_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.annual_pnl_prev_year))
                    }
                    Text(
                        text = "$selectedYear",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    IconButton(
                        onClick = { selectedYear += 1 },
                        modifier = Modifier.testTag("pnl_year_next_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.annual_pnl_next_year))
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PnlKpiCard(
                        label = stringResource(R.string.annual_pnl_net_revenue),
                        value = Formatters.formatCurrency(summary.netRevenue, cur),
                        accent = OceanBlue,
                        modifier = Modifier.weight(1f)
                    )
                    PnlKpiCard(
                        label = stringResource(R.string.annual_pnl_expenses),
                        value = Formatters.formatCurrency(summary.expensesNetTotal, cur),
                        accent = StatusOverdue,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PnlKpiCard(
                        label = stringResource(
                            R.string.annual_pnl_net_profit_margin,
                            String.format(Locale.US, "%.1f", summary.profitMarginPercent)
                        ),
                        value = Formatters.formatCurrency(summary.netProfit, cur),
                        accent = if (summary.netProfit >= 0.0) StatusPaid else StatusOverdue,
                        modifier = Modifier.weight(1f)
                    )
                    PnlKpiCard(
                        label = if (summary.netVatDue >= 0.0) {
                            stringResource(R.string.vat_net_due_label)
                        } else {
                            stringResource(R.string.vat_net_reclaim_label)
                        },
                        value = Formatters.formatCurrency(abs(summary.netVatDue), cur),
                        accent = if (summary.netVatDue >= 0.0) OceanBlue else StatusPaid,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = stringResource(
                        R.string.annual_pnl_meta,
                        summary.invoiceCount,
                        summary.creditNoteCount,
                        summary.expenseCount,
                        Formatters.formatCurrency(summary.creditNotesTotal, cur)
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.annual_pnl_monthly_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.annual_pnl_col_month), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.75f))
                            Text(stringResource(R.string.annual_pnl_col_rev), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.1f))
                            Text(stringResource(R.string.annual_pnl_col_exp), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.0f))
                            Text(stringResource(R.string.annual_pnl_col_profit), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.1f))
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        summary.monthlyRows.forEach { row ->
                            val hasActivity = row.netRevenue != 0.0 || row.expensesNet != 0.0 || row.creditNotes != 0.0
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = row.monthLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (hasActivity) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (hasActivity) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(0.75f)
                                )
                                Text(
                                    text = Formatters.formatCurrency(row.netRevenue, cur),
                                    fontSize = 11.sp,
                                    modifier = Modifier.weight(1.1f),
                                    maxLines = 1
                                )
                                Text(
                                    text = Formatters.formatCurrency(row.expensesNet, cur),
                                    fontSize = 11.sp,
                                    modifier = Modifier.weight(1.0f),
                                    maxLines = 1
                                )
                                Text(
                                    text = Formatters.formatCurrency(row.netProfit, cur),
                                    fontSize = 11.sp,
                                    fontWeight = if (hasActivity) FontWeight.Bold else FontWeight.Normal,
                                    color = when {
                                        !hasActivity -> MaterialTheme.colorScheme.onSurfaceVariant
                                        row.netProfit >= 0.0 -> StatusPaid
                                        else -> StatusOverdue
                                    },
                                    modifier = Modifier.weight(1.1f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { AnnualPnlExporter.exportAndSharePdf(context, summary, businessProfile) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("pnl_export_pdf_btn")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = OceanBlue, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.vat_export_pdf), color = OceanBlue, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { AnnualPnlExporter.exportAndShareCsv(context, summary, businessProfile) },
                    colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("pnl_export_csv_btn")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.vat_export_csv), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@Composable
private fun PnlKpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
        }
    }
}
