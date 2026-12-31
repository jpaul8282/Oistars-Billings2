package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BotConfigEntity
import com.example.data.local.BotOrderEntity
import com.example.data.local.BotPositionEntity
import com.example.data.local.WalletEntity
import com.example.data.service.MarketPricesSnapshot
import com.example.data.service.NeuralMarketPair
import com.example.data.service.StrategyPreset
import com.example.data.service.TradingMode
import com.example.data.service.WiseCorridor
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPending
import com.example.util.NeuralBotCsvExporter
import com.oistars.billings.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun WalletStripSection(
    mode: TradingMode,
    wallets: List<WalletEntity>,
    onResetPaperWallets: () -> Unit
) {
    val accent = if (mode == TradingMode.LIVE) StatusOverdue else StatusPaid
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${stringResource(R.string.neural_wallets_title)} (${mode.label})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (mode == TradingMode.PAPER) {
                OutlinedButton(
                    onClick = onResetPaperWallets,
                    modifier = Modifier.testTag("neural_reset_paper_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.neural_reset_paper),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.neural_reset_paper), maxLines = 1)
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            wallets.forEach { wallet ->
                Card(
                    modifier = Modifier.width(168.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = wallet.currency,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = accent
                            )
                            Surface(
                                color = accent.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = wallet.mode,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = formatWalletAmount(wallet.currency, wallet.availableBalance),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${stringResource(R.string.neural_wallet_available)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (wallet.lockedBalance > 0.0) {
                            Text(
                                text = "${stringResource(R.string.neural_wallet_locked)}: ${formatWalletAmount(wallet.currency, wallet.lockedBalance)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusPending,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun NeuralBotControlCard(
    config: BotConfigEntity,
    isRunningCycle: Boolean,
    onUpdateConfig: (BotConfigEntity) -> Unit,
    onKillSwitch: (Boolean) -> Unit,
    onRunCycle: () -> Unit,
    onApplyPreset: (StrategyPreset) -> Unit = {}
) {
    var maxOrderText by remember(config.maxOrderAmount) { mutableStateOf(formatPlainNumber(config.maxOrderAmount)) }
    var maxDailyLossText by remember(config.maxDailyLoss) { mutableStateOf(formatPlainNumber(config.maxDailyLoss)) }
    var stopLossText by remember(config.stopLossPercent) { mutableStateOf(formatPlainNumber(config.stopLossPercent)) }
    var takeProfitText by remember(config.takeProfitPercent) { mutableStateOf(formatPlainNumber(config.takeProfitPercent)) }
    var minConfSlider by remember(config.minConfidence) { mutableFloatStateOf(config.minConfidence.toFloat().coerceIn(0.5f, 0.95f)) }

    LaunchedEffect(
        config.maxOrderAmount,
        config.maxDailyLoss,
        config.minConfidence,
        config.stopLossPercent,
        config.takeProfitPercent
    ) {
        maxOrderText = formatPlainNumber(config.maxOrderAmount)
        maxDailyLossText = formatPlainNumber(config.maxDailyLoss)
        stopLossText = formatPlainNumber(config.stopLossPercent)
        takeProfitText = formatPlainNumber(config.takeProfitPercent)
        minConfSlider = config.minConfidence.toFloat().coerceIn(0.5f, 0.95f)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("neural_bot_control_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (config.killSwitch) StatusOverdue.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(OceanBlue.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Psychology,
                            contentDescription = stringResource(R.string.neural_bot_title),
                            tint = OceanBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.neural_bot_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (config.killSwitch) stringResource(R.string.neural_bot_kill_active) else "${config.symbol} • ${config.activeMode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (config.killSwitch) StatusOverdue else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (config.killSwitch) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
                Switch(
                    checked = config.enabled && !config.killSwitch,
                    onCheckedChange = { enabled ->
                        onUpdateConfig(config.copy(enabled = enabled, killSwitch = if (enabled) false else config.killSwitch))
                    },
                    modifier = Modifier.testTag("neural_bot_enable_switch"),
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = StatusPaid)
                )
            }

            // Symbol chips
            Text(
                text = stringResource(R.string.neural_bot_symbol),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NeuralMarketPair.SUPPORTED_PAIRS.forEach { pair ->
                    FilterChip(
                        selected = config.symbol.equals(pair.symbol, ignoreCase = true),
                        onClick = { onUpdateConfig(config.copy(symbol = pair.symbol)) },
                        label = { Text(pair.symbol, maxLines = 1) },
                        modifier = Modifier.testTag("neural_symbol_${pair.symbol.replace("/", "_")}")
                    )
                }
            }

            // Strategy Presets
            Text(
                text = stringResource(R.string.neural_preset_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val activePreset = StrategyPreset.fromString(config.strategyPreset)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StrategyPreset.entries.forEach { preset ->
                    val presetLabel = when (preset) {
                        StrategyPreset.CONSERVATIVE -> stringResource(R.string.neural_preset_conservative)
                        StrategyPreset.BALANCED -> stringResource(R.string.neural_preset_balanced)
                        StrategyPreset.MOMENTUM -> stringResource(R.string.neural_preset_momentum)
                    }
                    FilterChip(
                        selected = activePreset == preset,
                        onClick = { onApplyPreset(preset) },
                        label = { Text(presetLabel, maxLines = 1) },
                        modifier = Modifier.testTag("neural_preset_${preset.name.lowercase()}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = maxOrderText,
                    onValueChange = { maxOrderText = it },
                    label = { Text(stringResource(R.string.neural_bot_max_order)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_max_order_input")
                )
                OutlinedTextField(
                    value = maxDailyLossText,
                    onValueChange = { maxDailyLossText = it },
                    label = { Text(stringResource(R.string.neural_bot_max_daily_loss)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_max_daily_loss_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = stopLossText,
                    onValueChange = { stopLossText = it },
                    label = { Text(stringResource(R.string.neural_sl_percent)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_sl_percent_input")
                )
                OutlinedTextField(
                    value = takeProfitText,
                    onValueChange = { takeProfitText = it },
                    label = { Text(stringResource(R.string.neural_tp_percent)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_tp_percent_input")
                )
            }

            Column {
                Text(
                    text = stringResource(R.string.neural_bot_min_confidence, (minConfSlider * 100).toInt()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Slider(
                    value = minConfSlider,
                    onValueChange = { minConfSlider = it },
                    valueRange = 0.50f..0.95f,
                    modifier = Modifier.testTag("neural_confidence_slider")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val parsedOrder = maxOrderText.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0.0 } ?: config.maxOrderAmount
                        val parsedLoss = maxDailyLossText.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0.0 } ?: config.maxDailyLoss
                        val parsedSl = stopLossText.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0.0 } ?: config.stopLossPercent
                        val parsedTp = takeProfitText.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0.0 } ?: config.takeProfitPercent
                        onUpdateConfig(
                            config.copy(
                                maxOrderAmount = parsedOrder,
                                maxDailyLoss = parsedLoss,
                                minConfidence = minConfSlider.toDouble(),
                                stopLossPercent = parsedSl,
                                takeProfitPercent = parsedTp
                            )
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_save_limits_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.neural_bot_save_limits), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = onRunCycle,
                    enabled = !isRunningCycle,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_run_cycle_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = OceanBlue)
                ) {
                    if (isRunningCycle) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isRunningCycle) stringResource(R.string.neural_bot_running) else stringResource(R.string.neural_bot_run_cycle),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.neural_signal_alerts_title),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.neural_signal_alerts_sub),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.signalAlertsEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateConfig(config.copy(signalAlertsEnabled = enabled))
                    },
                    modifier = Modifier.testTag("neural_signal_alerts_switch")
                )
            }

            HorizontalDivider()

            Button(
                onClick = { onKillSwitch(!config.killSwitch) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("neural_kill_switch_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (config.killSwitch) StatusPaid else StatusOverdue
                )
            ) {
                Icon(
                    imageVector = if (config.killSwitch) Icons.Default.CheckCircle else Icons.Default.Dangerous,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (config.killSwitch) stringResource(R.string.neural_bot_reset_kill) else stringResource(R.string.neural_bot_kill_switch),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun GlobalFundingAndWiseCards(
    mode: TradingMode,
    marketPrices: MarketPricesSnapshot,
    onFundWallet: (currency: String, amount: Double) -> Unit,
    onSendWisePayout: (corridor: WiseCorridor, amount: Double, recipientId: String) -> Unit
) {
    val fundingCurrencies = listOf("EUR", "USD", "GBP", "USDC")
    var selectedFundCurrency by remember { mutableStateOf("EUR") }
    var fundAmountText by remember { mutableStateOf("500") }

    var selectedCorridor by remember { mutableStateOf(WiseCorridor.EUR) }
    var payoutAmountText by remember { mutableStateOf("250") }
    var recipientId by remember { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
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
                Icon(Icons.Default.AddCard, contentDescription = null, tint = StatusPaid, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(stringResource(R.string.neural_funding_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.neural_funding_subtitle), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                fundingCurrencies.forEach { curr ->
                    FilterChip(
                        selected = selectedFundCurrency == curr,
                        onClick = { selectedFundCurrency = curr },
                        label = { Text(curr) }
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = fundAmountText,
                    onValueChange = { fundAmountText = it },
                    label = { Text("${stringResource(R.string.neural_funding_amount)} ($selectedFundCurrency)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_fund_amount_input")
                )
                Button(
                    onClick = {
                        val amt = fundAmountText.replace(",", ".").toDoubleOrNull() ?: 0.0
                        onFundWallet(selectedFundCurrency, amt)
                    },
                    modifier = Modifier.testTag("neural_fund_wallet_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusPaid)
                ) {
                    Text(stringResource(R.string.neural_funding_button), maxLines = 1)
                }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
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
                Icon(Icons.Default.Public, contentDescription = null, tint = OceanBlue, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(stringResource(R.string.neural_wise_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.neural_wise_subtitle), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WiseCorridor.entries.forEach { corridor ->
                    FilterChip(
                        selected = selectedCorridor == corridor,
                        onClick = { selectedCorridor = corridor },
                        label = { Text("${corridor.currency} • ${corridor.regionLabel}", maxLines = 1) }
                    )
                }
            }
            Text(
                text = "Rail: ${selectedCorridor.railName} (${mode.label})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = recipientId,
                onValueChange = { recipientId = it },
                label = { Text(stringResource(R.string.neural_wise_recipient)) },
                placeholder = { Text(selectedCorridor.recipientHint) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("neural_wise_recipient_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = payoutAmountText,
                    onValueChange = { payoutAmountText = it },
                    label = { Text("${stringResource(R.string.neural_wise_amount)} (${selectedCorridor.currency})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_wise_amount_input")
                )
                Button(
                    onClick = {
                        val amt = payoutAmountText.replace(",", ".").toDoubleOrNull() ?: 0.0
                        onSendWisePayout(selectedCorridor, amt, recipientId)
                    },
                    modifier = Modifier.testTag("neural_wise_send_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (mode == TradingMode.LIVE) StatusOverdue else OceanBlue
                    )
                ) {
                    Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.neural_wise_send), maxLines = 1)
                }
            }
            val parsedPayout = payoutAmountText.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0.0 } ?: 0.0
            val debitCurrency = if (selectedCorridor.currency in listOf("EUR", "GBP", "USD", "USDC")) selectedCorridor.currency else "EUR"
            val estDelivered = marketPrices.corridorPreview(parsedPayout, debitCurrency, selectedCorridor)
            Surface(
                color = OceanBlue.copy(alpha = 0.08f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val fxLabel = if (marketPrices.isLiveFx) "Live FX" else "Offline ref FX"
                Text(
                    text = "Est. recipient: ${String.format(Locale.US, "%,.2f", estDelivered)} ${selectedCorridor.currency} (debit $debitCurrency • $fxLabel)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
internal fun BotOrdersHistorySection(
    mode: TradingMode,
    orders: List<BotOrderEntity>,
    positions: List<BotPositionEntity> = emptyList()
) {
    val context = LocalContext.current
    val formatter = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${stringResource(R.string.neural_orders_title)} (${orders.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(
                onClick = { NeuralBotCsvExporter.exportAndShareCsv(context, mode, orders, positions) },
                enabled = orders.isNotEmpty() || positions.any { it.mode.equals(mode.label, ignoreCase = true) },
                modifier = Modifier.testTag("neural_export_csv_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = stringResource(R.string.neural_export_csv),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.neural_export_csv), maxLines = 1)
            }
        }
        if (orders.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = stringResource(R.string.neural_orders_empty, mode.label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            orders.take(25).forEach { order ->
                val isBuy = order.side.equals("BUY", ignoreCase = true)
                val sideColor = if (isBuy) StatusPaid else StatusOverdue
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(color = sideColor.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = order.side.uppercase(Locale.US),
                                        color = sideColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(order.symbol, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Text(order.mode, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Qty ${String.format(Locale.US, "%.5f", order.qty)} @ ${String.format(Locale.US, "%.2f", order.price)} • ${(order.signalConfidence * 100).toInt()}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${order.brokerOrderId.ifBlank { order.id }} • ${formatter.format(Date(order.createdAt))}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = String.format(Locale.US, "%.2f", order.notionalAmount),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = order.status,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (order.status.equals("FILLED", true) || order.status.equals("SUBMITTED", true)) StatusPaid else StatusPending
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatWalletAmount(currency: String, amount: Double): String {
    val prefix = when (currency.uppercase(Locale.US)) {
        "EUR" -> "€"
        "USD" -> "$"
        "GBP" -> "£"
        else -> ""
    }
    val formatted = String.format(Locale.US, "%,.2f", amount)
    return if (prefix.isNotEmpty()) "$prefix$formatted" else "$formatted $currency"
}

private fun formatPlainNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.US, "%.2f", value)
