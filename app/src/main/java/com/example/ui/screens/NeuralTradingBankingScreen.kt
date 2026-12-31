package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BotConfigEntity
import com.example.data.local.BotOrderEntity
import com.example.data.local.BotPositionEntity
import com.example.data.local.WalletEntity
import com.example.data.service.KycState
import com.example.data.service.KycSubmissionRequest
import com.example.data.service.LiveReadinessSnapshot
import com.example.data.service.MarketPricesSnapshot
import com.example.data.service.NeuralPnlSummary
import com.example.data.service.StrategyPreset
import com.example.data.service.TradingMode
import com.example.data.service.WiseCorridor
import com.example.ui.theme.NavyDark
import com.example.ui.theme.NavyMedium
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPending
import com.oistars.billings.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeuralTradingBankingScreen(
    config: BotConfigEntity,
    wallets: List<WalletEntity>,
    orders: List<BotOrderEntity>,
    positions: List<BotPositionEntity>,
    pnlSummary: NeuralPnlSummary,
    marketPrices: MarketPricesSnapshot,
    isRefreshingPrices: Boolean,
    liveReadiness: LiveReadinessSnapshot,
    isRunningCycle: Boolean,
    statusMessage: String?,
    onBack: () -> Unit,
    onSwitchMode: (TradingMode) -> Unit,
    onUpdateConfig: (BotConfigEntity) -> Unit,
    onKillSwitch: (Boolean) -> Unit,
    onRunCycle: () -> Unit,
    onClosePosition: (BotPositionEntity) -> Unit,
    onRefreshPrices: () -> Unit,
    onConvertFx: (fromCurrency: String, toCurrency: String, amount: Double) -> Unit,
    onSubmitKyc: (KycSubmissionRequest) -> Unit,
    onFundWallet: (currency: String, amount: Double) -> Unit,
    onSendWisePayout: (corridor: WiseCorridor, amount: Double, recipientId: String) -> Unit,
    onResetPaperWallets: () -> Unit,
    onApplyPreset: (StrategyPreset) -> Unit = {},
    onCheckSlTp: () -> Unit = {}
) {
    BackHandler { onBack() }

    val activeMode = TradingMode.fromString(config.activeMode)
    val kycState = KycState.fromString(config.kycStatus)
    val modeWallets = remember(wallets, activeMode) {
        wallets.filter { it.mode.equals(activeMode.label, ignoreCase = true) }
    }
    val modeOrders = remember(orders, activeMode) {
        orders.filter { it.mode.equals(activeMode.label, ignoreCase = true) }
    }
    var showLiveConfirmDialog by remember { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.neural_studio_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = stringResource(R.string.neural_studio_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("neural_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.neural_back_cd)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Mode Switcher Hero Card
            ModeIsolationHeroCard(
                activeMode = activeMode,
                kycState = kycState,
                liveReadiness = liveReadiness,
                onSelectPaper = { onSwitchMode(TradingMode.PAPER) },
                onRequestLive = { showLiveConfirmDialog = true }
            )

            // Live status feedback banner
            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (activeMode == TradingMode.LIVE && !liveReadiness.canExecuteLive) {
                        StatusPending.copy(alpha = 0.14f)
                    } else {
                        OceanBlue.copy(alpha = 0.12f)
                    },
                    border = BorderStroke(1.dp, OceanBlue.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("neural_status_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = OceanBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Compact Portfolio P&L Curve + Daily Loss Cap + Live Price Feed
            NeuralPnlChartCard(
                mode = activeMode,
                config = config,
                pnlSummary = pnlSummary,
                marketPrices = marketPrices,
                isRefreshingPrices = isRefreshingPrices,
                onRefreshPrices = onRefreshPrices
            )

            // Multi-currency wallets isolated by active mode
            WalletStripSection(
                mode = activeMode,
                wallets = modeWallets,
                onResetPaperWallets = onResetPaperWallets
            )

            // Atomic Wallet FX Conversion
            WalletFxConversionCard(
                mode = activeMode,
                marketPrices = marketPrices,
                onConvertFx = onConvertFx
            )

            // Open Positions with Live Mark-to-Market P&L
            OpenPositionsSection(
                mode = activeMode,
                positions = positions,
                marketPrices = marketPrices,
                onClosePosition = onClosePosition,
                onCheckSlTp = onCheckSlTp
            )

            // Neural Bot Control Card
            NeuralBotControlCard(
                config = config,
                isRunningCycle = isRunningCycle,
                onUpdateConfig = onUpdateConfig,
                onKillSwitch = onKillSwitch,
                onRunCycle = onRunCycle,
                onApplyPreset = onApplyPreset
            )

            // Honest KYC Onboarding & Status Tracking
            KycOnboardingCard(
                config = config,
                onSubmitKyc = onSubmitKyc
            )

            // Global Funding & Wise Cross-Border Payout Cards
            GlobalFundingAndWiseCards(
                mode = activeMode,
                marketPrices = marketPrices,
                onFundWallet = onFundWallet,
                onSendWisePayout = onSendWisePayout
            )

            // Mode-scoped Order History
            BotOrdersHistorySection(
                mode = activeMode,
                orders = modeOrders,
                positions = positions
            )
        }
    }

    if (showLiveConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showLiveConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = StatusOverdue
                )
            },
            title = { Text(stringResource(R.string.neural_switch_live_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.neural_switch_live_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showLiveConfirmDialog = false
                        onSwitchMode(TradingMode.LIVE)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusOverdue),
                    modifier = Modifier.testTag("neural_confirm_live_button")
                ) {
                    Text(stringResource(R.string.neural_switch_live_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showLiveConfirmDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ModeIsolationHeroCard(
    activeMode: TradingMode,
    kycState: KycState,
    liveReadiness: LiveReadinessSnapshot,
    onSelectPaper: () -> Unit,
    onRequestLive: () -> Unit
) {
    val isLive = activeMode == TradingMode.LIVE
    val accent = if (isLive) StatusOverdue else StatusPaid
    val bannerText = when {
        !isLive -> stringResource(R.string.neural_mode_paper_banner)
        liveReadiness.canExecuteLive -> stringResource(R.string.neural_mode_live_banner_ready)
        else -> stringResource(R.string.neural_mode_live_banner_blocked)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
        color = Color.Transparent,
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = if (isLive) {
                            listOf(Color(0xFF45121A), NavyDark)
                        } else {
                            listOf(NavyMedium, NavyDark)
                        }
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = accent.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f))
                ) {
                    Text(
                        text = "${activeMode.label} MODE",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    color = Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(99.dp)
                ) {
                    Text(
                        text = stringResource(R.string.neural_kyc_label, kycState.label),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = bannerText,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.92f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onSelectPaper,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_mode_paper_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (!isLive) StatusPaid else Color.White.copy(alpha = 0.14f),
                        contentColor = Color.White
                    )
                ) {
                    Text(stringResource(R.string.neural_mode_paper), fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onRequestLive,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("neural_mode_live_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isLive) StatusOverdue else Color.White.copy(alpha = 0.14f),
                        contentColor = Color.White
                    )
                ) {
                    Text(stringResource(R.string.neural_mode_live), fontWeight = FontWeight.Bold)
                }
            }

            if (isLive && liveReadiness.missingRequirements.isNotEmpty()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        liveReadiness.missingRequirements.forEach { req ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = StatusPending,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = req,
                                    color = Color.White.copy(alpha = 0.9f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            } else if (isLive) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusPaid, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.neural_live_all_green),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}
