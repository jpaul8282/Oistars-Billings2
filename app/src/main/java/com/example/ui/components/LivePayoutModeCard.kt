package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.example.data.service.PayoutModeReadiness
import com.example.ui.theme.OceanBlue
import com.example.ui.theme.StatusOverdue
import com.example.ui.theme.StatusPaid
import com.example.ui.theme.StatusPending
import com.oistars.billings.R

@Composable
fun LivePayoutModeCard(
    livePayoutMode: Boolean,
    readiness: PayoutModeReadiness,
    isSyncing: Boolean,
    onToggleLivePayoutMode: (Boolean) -> Unit,
    onCheckReadiness: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showEnableConfirm by remember { mutableStateOf(false) }

    val badgeColor = when {
        livePayoutMode && readiness.canDispatchLive -> StatusPaid
        livePayoutMode -> StatusPending
        else -> OceanBlue
    }
    val badgeText = when {
        livePayoutMode && readiness.canDispatchLive -> stringResource(R.string.payout_mode_badge_live_ready)
        livePayoutMode -> stringResource(R.string.payout_mode_badge_live_pending)
        else -> stringResource(R.string.payout_mode_badge_ledger)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_payout_mode_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = stringResource(R.string.payout_mode_title),
                            tint = badgeColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.payout_mode_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = badgeColor.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    color = badgeColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                        .testTag("payout_mode_status_badge")
                                )
                            }
                        }
                        Text(
                            text = if (livePayoutMode) {
                                stringResource(R.string.payout_mode_desc_live)
                            } else {
                                stringResource(R.string.payout_mode_desc_ledger)
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Switch(
                    checked = livePayoutMode,
                    onCheckedChange = { enable ->
                        if (enable) {
                            showEnableConfirm = true
                        } else {
                            onToggleLivePayoutMode(false)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = badgeColor
                    ),
                    modifier = Modifier.testTag("toggle_live_payout_mode")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.payout_mode_readiness_title),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ReadinessRow(
                    label = stringResource(R.string.payout_check_iban_bic),
                    ready = readiness.validIban && readiness.validBic
                )
                ReadinessRow(
                    label = stringResource(R.string.payout_check_backend, readiness.backendUrlLabel),
                    ready = readiness.backendUrlConfigured
                )
                ReadinessRow(
                    label = stringResource(R.string.payout_check_live_rail),
                    ready = readiness.hasLiveRail
                )
                ReadinessRow(
                    label = stringResource(R.string.payout_check_auth),
                    ready = readiness.authSessionReady
                )
            }

            if (livePayoutMode && !readiness.canDispatchLive) {
                Surface(
                    color = StatusPending.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.payout_mode_blocked_notice),
                        fontSize = 11.sp,
                        color = StatusPending,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            OutlinedButton(
                onClick = onCheckReadiness,
                enabled = !isSyncing,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_check_live_payout_readiness")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = OceanBlue
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.payout_mode_check_readiness),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        }
    }

    if (showEnableConfirm) {
        AlertDialog(
            onDismissRequest = { showEnableConfirm = false },
            title = {
                Text(
                    text = stringResource(R.string.payout_mode_confirm_title),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(stringResource(R.string.payout_mode_confirm_body))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEnableConfirm = false
                        onToggleLivePayoutMode(true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (readiness.canDispatchLive) StatusPaid else StatusOverdue
                    ),
                    modifier = Modifier.testTag("btn_confirm_enable_live_payout")
                ) {
                    Text(
                        text = stringResource(R.string.payout_mode_confirm_enable),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showEnableConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ReadinessRow(
    label: String,
    ready: Boolean
) {
    val tint = if (ready) StatusPaid else StatusPending
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (ready) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (ready) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
