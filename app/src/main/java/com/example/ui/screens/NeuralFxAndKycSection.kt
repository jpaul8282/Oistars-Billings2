package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BotConfigEntity
import com.example.data.service.KycOnboardingService
import com.example.data.service.KycState
import com.example.data.service.KycSubmissionRequest
import com.example.data.service.MarketPricesSnapshot
import com.example.data.service.TradingMode
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPending
import com.oistars.billings.R
import java.util.Locale

@Composable
internal fun WalletFxConversionCard(
    mode: TradingMode,
    marketPrices: MarketPricesSnapshot,
    onConvertFx: (fromCurrency: String, toCurrency: String, amount: Double) -> Unit
) {
    val currencies = listOf("EUR", "USD", "GBP", "USDC")
    var fromCurrency by remember { mutableStateOf("EUR") }
    var toCurrency by remember { mutableStateOf("USD") }
    var amountText by remember { mutableStateOf("200") }

    val parsedAmount = amountText.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.0
    val previewRate = marketPrices.rate(fromCurrency, toCurrency)
    val previewOut = marketPrices.convert(parsedAmount, fromCurrency, toCurrency)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("neural_fx_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CurrencyExchange, contentDescription = null, tint = OceanBlue, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "${stringResource(R.string.neural_fx_title)} (${mode.label})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.neural_fx_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(stringResource(R.string.neural_fx_from), style = MaterialTheme.typography.labelSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                currencies.forEach { c ->
                    FilterChip(
                        selected = fromCurrency == c,
                        onClick = {
                            fromCurrency = c
                            if (toCurrency == c) toCurrency = currencies.first { it != c }
                        },
                        label = { Text(c) }
                    )
                }
            }

            Text(stringResource(R.string.neural_fx_to), style = MaterialTheme.typography.labelSmall)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                currencies.filter { it != fromCurrency }.forEach { c ->
                    FilterChip(
                        selected = toCurrency == c,
                        onClick = { toCurrency = c },
                        label = { Text(c) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("$fromCurrency") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_fx_amount_input")
                )
                Button(
                    onClick = { onConvertFx(fromCurrency, toCurrency, parsedAmount) },
                    enabled = parsedAmount > 0.0 && fromCurrency != toCurrency,
                    colors = ButtonDefaults.buttonColors(containerColor = OceanBlue),
                    modifier = Modifier.testTag("neural_fx_convert_button")
                ) {
                    Text(stringResource(R.string.neural_fx_convert_button), maxLines = 1)
                }
            }

            Surface(
                color = OceanBlue.copy(alpha = 0.08f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "1 $fromCurrency = ${String.format(Locale.US, "%.4f", previewRate)} $toCurrency  •  Est. ${String.format(Locale.US, "%,.2f", previewOut)} $toCurrency",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }
    }
}

@Composable
internal fun KycOnboardingCard(
    config: BotConfigEntity,
    onSubmitKyc: (KycSubmissionRequest) -> Unit
) {
    val kycState = KycState.fromString(config.kycStatus)
    val badgeColor = when (kycState) {
        KycState.VERIFIED -> StatusPaid
        KycState.PENDING -> StatusPending
        KycState.REJECTED -> StatusOverdue
        KycState.UNVERIFIED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    var legalName by remember(config.kycLegalName) { mutableStateOf(config.kycLegalName) }
    var countryCode by remember(config.kycCountryCode) { mutableStateOf(config.kycCountryCode.ifBlank { "NL" }) }
    var docType by remember(config.kycDocType) { mutableStateOf(config.kycDocType.ifBlank { "Passport" }) }
    var docRef by remember(config.kycRefId) { mutableStateOf(config.kycRefId) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("neural_kyc_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Badge, contentDescription = null, tint = badgeColor, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.neural_kyc_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.neural_kyc_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = badgeColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(99.dp)
                ) {
                    Text(
                        text = kycState.label,
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = legalName,
                    onValueChange = { legalName = it },
                    label = { Text(stringResource(R.string.neural_kyc_legal_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_kyc_name_input")
                )
                OutlinedTextField(
                    value = countryCode,
                    onValueChange = { countryCode = it.take(2).uppercase(Locale.US) },
                    label = { Text(stringResource(R.string.neural_kyc_country)) },
                    singleLine = true,
                    modifier = Modifier
                        .width(96.dp)
                        .testTag("neural_kyc_country_input")
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KycOnboardingService.SUPPORTED_DOC_TYPES.forEach { dt ->
                    FilterChip(
                        selected = docType == dt,
                        onClick = { docType = dt },
                        label = { Text(dt, maxLines = 1) }
                    )
                }
            }

            OutlinedTextField(
                value = docRef,
                onValueChange = { docRef = it },
                label = { Text(stringResource(R.string.neural_kyc_doc_ref)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("neural_kyc_doc_ref_input")
            )

            Button(
                onClick = {
                    onSubmitKyc(
                        KycSubmissionRequest(
                            legalName = legalName,
                            countryCode = countryCode,
                            docType = docType,
                            docReference = docRef
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("neural_kyc_submit_button"),
                colors = ButtonDefaults.buttonColors(containerColor = OceanBlue)
            ) {
                Text(stringResource(R.string.neural_kyc_submit), fontWeight = FontWeight.Bold)
            }
        }
    }
}
